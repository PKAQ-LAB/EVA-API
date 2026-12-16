package org.pkaq.core.auth.authentication.filter;

import org.pkaq.core.auth.config.JwtAccessProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.auth.AuthCodes;
import org.pkaq.core.auth.config.RegistrationPolicy;
import org.pkaq.core.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.core.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.core.auth.spi.model.AccountSnapshot;
import org.pkaq.core.auth.spi.IAccountQuery;
import org.pkaq.core.auth.util.CacheTokenUtil;
import org.pkaq.core.auth.spi.ITenantAuthRouter;
import org.pkaq.core.auth.tenant.TenantLoginIdentity;
import org.pkaq.core.auth.spi.ITenantIdentityResolver;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.enums.FrozenEnumm;
import org.pkaq.core.exception.BizException;
import org.pkaq.core.jwt.JwtUtil;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.threaduser.ThreadUser;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.pkaq.core.util.StrUtils;
import org.pkaq.web.core.utils.ResponseUtil;
import org.pkaq.web.core.utils.TokenUtils;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * JWT认证过滤器
 * 从JWT中解析用户信息、校验permVer、检查RBAC资源权限
 *
 * @author PKAQ
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(200)
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final EvaConfig evaConfig;
    private final CacheTokenUtil cacheTokenUtil;
    private final TokenUtils tokenUtil;
    private final IAccountQuery accountQuery;
    private final ResourceAuthorizationService resourceAuthorizationService;
    private final ITenantIdentityResolver tenantLoginResolver;
    private final ITenantAuthRouter tenantAuthRoutingService;

    private final AuthPermissionContextService permissionContextService;
    private final JwtAccessProperties jwtAccess;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {

        String requestPath = resolveRequestPath(request);
        if ("POST".equals(request.getMethod()) && ("/auth/login".equals(requestPath)
                || "/auth/native/login".equals(requestPath) || "/auth/getAlpha".equals(requestPath))) {
            chain.doFilter(request, response);
            return;
        }
        if (RegistrationPolicy.isPublicRequest(evaConfig, jwtAccess, request.getMethod(), requestPath)) {
            chain.doFilter(request, response);
            return;
        }
        boolean sessionStatus = "GET".equals(request.getMethod()) && "/auth/session".equals(requestPath);
        if (!sessionStatus && !jwtAccess.matches(evaConfig.getAuth(), requestPath)) {
            chain.doFilter(request, response);
            return;
        }

        boolean isvalid = false;
        String authToken = tokenUtil.getToken(request);
        if (StrUtils.isNotBlank(authToken)) {
            try {
                // 验证token是否合法
                isvalid = jwtUtil.valid(authToken) && jwtUtil.isAccessToken(authToken);
                Long uid = isvalid ? jwtUtil.getUid(authToken) : null;
                long tenantId = isvalid ? jwtUtil.getTenantId(authToken) : 0L;
                String sessionId = isvalid ? jwtUtil.getSessionId(authToken) : null;
                if (isvalid && evaConfig.getTenant().isSchemaMode()) {
                    TenantLoginIdentity identity = tenantLoginResolver.resolveId(tenantId);
                    isvalid = identity.schemaGeneration() == jwtUtil.getSchemaGeneration(authToken);
                }
                if (isvalid) {
                    String channel = TokenUtils.channel(request);
                    if (StrUtils.isBlank(sessionId)
                            || !cacheTokenUtil.matchesChannelToken(tenantId, uid, sessionId, channel, authToken, false)) {
                        response.setHeader("X-EVA-Auth-Rejected", "1");
                        ResponseUtil.write(response, Response.failure(AuthCodes.LOGIN_EXPIRED));
                        return;
                    }
                    cacheTokenUtil.touchSession(tenantId, uid, sessionId);
                }
            } catch (AuthenticationException e) {
                response.setHeader("X-EVA-Auth-Rejected", "1");
                ResponseUtil.write(response, Response.failure(AuthCodes.LOGIN_EXPIRED));
                return;
            }
        } else {
            log.warn("couldn't find bearer string, will ignore the header");
        }

        if (isvalid) {
            long uid = jwtUtil.getUid(authToken);
            long tenantId = jwtUtil.getTenantId(authToken);
            String account = jwtUtil.getAccount(authToken);

            if (StrUtils.isNotBlank(account)) {
                // JWT仅携带权限版本，不将其中的角色声明作为本次请求的授权依据。
                long tokenPermVer = jwtUtil.getPermVer(authToken);

                AccountSnapshot authState = evaConfig.getTenant().isSchemaMode()
                        ? tenantAuthRoutingService.execute(tenantId, () -> accountQuery.getAccountState(uid))
                        : accountQuery.getAccountState(uid);
                if (authState == null) {
                    ResponseUtil.write(response, Response.failure(AuthCodes.LOGIN_EXPIRED));
                    return;
                }
                if (FrozenEnumm.FROZEN == authState.getFrozen()) {
                    ResponseUtil.write(response, Response.failure(AuthCodes.ACCOUNT_LOCKED));
                    return;
                }
                if (evaConfig.isSaasMode() && isTenantUnavailable(authState)) {
                    ResponseUtil.write(response, Response.failure(AuthCodes.LOGIN_TENANT_AUTH_EXPIRED));
                    return;
                }

                // 校验权限版本号：不一致即要求重新登录
                long dbPermVer = authState.getPermVer() == null ? 0L : authState.getPermVer();
                if (dbPermVer != tokenPermVer) {
                    log.warn("用户 {} 权限已变更, tokenPermVer={}, dbPermVer={}", account, tokenPermVer, dbPermVer);
                    ResponseUtil.write(response, Response.failure(AuthCodes.PERM_VER_CHANGED));
                    return;
                }

                ThreadUser currentUser = permissionContextService.buildUser(uid, tenantId, account, authState);
                List<Long> roleIds = currentUser.getRolesMap().keySet().stream().toList();
                if (!sessionStatus && !resourceAuthorizationService.hasPermission(tenantId, roleIds, request.getMethod(), requestPath)) {
                    log.warn("用户 {} 无权访问: {} {}", account, request.getMethod(), requestPath);
                    ResponseUtil.write(response, Response.failure(AuthCodes.RESOURCE_FORBIDDEN));
                    return;
                }

                request.setAttribute("eva.auth.sessionId", jwtUtil.getSessionId(authToken));
                // 设置SecurityContext
                List<SimpleGrantedAuthority> authorities = roleIds == null || roleIds.isEmpty()
                        ? Collections.emptyList()
                        : roleIds.stream().map(id -> new SimpleGrantedAuthority("ROLE_" + id)).toList();
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(account, null, authorities);
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);

                ThreadUserHelper.runWithUser(currentUser, () -> {
                    try {
                        chain.doFilter(request, response);
                    } catch (IOException | ServletException e) {
                        throw new BizException(CommonCodes.SERVER_ERROR);
                    }
                });
            }
        } else {
            // 没有有效的token, 让Spring Security后续过滤器处理认证
            chain.doFilter(request, response);
        }
    }

    /**
     * 判断租户是否不可用。
     */
    private boolean isTenantUnavailable(AccountSnapshot authState) {
        if (FrozenEnumm.FROZEN == authState.getTenantFrozen()) {
            return true;
        }
        return authState.getTenantExpirationDate() != null
                && !authState.getTenantExpirationDate().after(new Date());
    }

    /**
     * 获取去除 context-path 后的请求路径。
     */
    private String resolveRequestPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        if (StrUtils.isNotBlank(servletPath)) {
            return servletPath;
        }
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();
        // 仅剥离真实上下文路径段，防止/api错误匹配/apix等相似前缀。
        if (StrUtils.isNotBlank(contextPath) && null != requestUri
                && (requestUri.equals(contextPath) || requestUri.startsWith(contextPath + "/"))) {
            return requestUri.substring(contextPath.length());
        }
        return requestUri;
    }

}
