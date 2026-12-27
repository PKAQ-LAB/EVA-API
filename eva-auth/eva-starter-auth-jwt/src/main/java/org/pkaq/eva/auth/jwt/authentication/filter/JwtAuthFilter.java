package org.pkaq.eva.auth.jwt.authentication.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.eva.auth.jwt.config.JwtAccessProperties;
import org.pkaq.eva.auth.jwt.config.RegistrationPolicy;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.auth.jwt.util.TokenUtils;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.IAccountQuery;
import org.pkaq.eva.auth.spi.ITenantAuthRouter;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.auth.tenant.TenantLoginIdentity;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.util.ResponseUtil;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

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

    // JWT 签发与校验工具
    private final JwtUtil jwtUtil;

    // EVA 应用配置
    private final AuthConfig evaConfig;

    // JWT 设备凭据缓存工具
    private final CacheTokenUtil cacheTokenUtil;

    // 从请求头或 Cookie 读取令牌的工具
    private final TokenUtils tokenUtil;

    // 账号有效性与认证状态查询接口
    private final IAccountQuery accountQuery;

    // 资源访问权限校验服务
    private final ResourceAuthorizationService resourceAuthorizationService;

    // 登录租户身份解析器
    private final ITenantIdentityResolver tenantLoginResolver;

    // 租户认证查询路由服务
    private final ITenantAuthRouter tenantAuthRoutingService;

    // 认证用户权限上下文构建服务
    private final AuthPermissionContextService permissionContextService;

    // JWT 保护路径配置
    private final JwtAccessProperties jwtAccess;

    /**
     * 校验请求的登录身份。
     * 检查凭据、租户、权限版本和接口权限，在请求期间绑定用户上下文。
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {

        String requestPath = resolveRequestPath(request);

        // 登录和换发入口交由各自的认证处理器校验
        if ("POST".equals(request.getMethod()) && ("/auth/login".equals(requestPath)
                || "/auth/native/login".equals(requestPath) || "/auth/getAlpha".equals(requestPath))) {
            chain.doFilter(request, response);
            return;
        }

        // 允许已开放的注册入口匿名访问
        if (RegistrationPolicy.isPublicRequest(evaConfig, jwtAccess, request.getMethod(), requestPath)) {
            chain.doFilter(request, response);
            return;
        }
        boolean sessionStatus = "GET".equals(request.getMethod()) && "/auth/session".equals(requestPath);

        // 会话探测之外的非受管路径跳过令牌认证
        if (!sessionStatus && !jwtAccess.matches(evaConfig.getAuth(), requestPath)) {
            chain.doFilter(request, response);
            return;
        }

        boolean isvalid = false;
        String authToken = tokenUtil.getToken(request);

        // 收到访问凭据后才执行签名和有效期校验
        if (StringUtils.hasText(authToken)) {
            try {
                // 验证token是否合法
                isvalid = jwtUtil.valid(authToken) && jwtUtil.isAccessToken(authToken);
                Long uid = isvalid ? jwtUtil.getUid(authToken) : null;
                long tenantId = isvalid ? jwtUtil.getTenantId(authToken) : 0L;
                String sessionId = isvalid ? jwtUtil.getSessionId(authToken) : null;

                // 分库模式还需核验令牌中的租户代次
                if (isvalid && evaConfig.getTenant().isSchemaMode()) {
                    TenantLoginIdentity identity = tenantLoginResolver.resolveId(tenantId);
                    isvalid = identity.schemaGeneration() == jwtUtil.getSchemaGeneration(authToken);
                }

                // 校验访问令牌所属客户端与当前会话
                if (isvalid) {
                    String channel = TokenUtils.channel(request);

                    // 会话缺失或凭据不匹配时明确通知客户端认证被拒
                    if (!StringUtils.hasText(sessionId)
                            || !cacheTokenUtil.matchesChannelToken(tenantId, uid, sessionId, channel, authToken, false)) {
                        response.setHeader("X-EVA-Auth-Rejected", "1");
                        ResponseUtil.write(request, response, Response.failure(AuthCodes.LOGIN_EXPIRED));
                        return;
                    }
                    cacheTokenUtil.touchSession(tenantId, uid, sessionId);
                }
            } catch (AuthenticationException e) {
                response.setHeader("X-EVA-Auth-Rejected", "1");
                ResponseUtil.write(request, response, Response.failure(AuthCodes.LOGIN_EXPIRED));
                return;
            }
        } else {
            log.warn("couldn't find bearer string, will ignore the header");
        }

        // 凭据有效后提取身份并核对账号现状
        if (isvalid) {
            long uid = jwtUtil.getUid(authToken);
            long tenantId = jwtUtil.getTenantId(authToken);
            String account = jwtUtil.getAccount(authToken);

            // 凭据携带账号时核验其权限版本
            if (StringUtils.hasText(account)) {
                // JWT仅携带权限版本，不将其中的角色声明作为本次请求的授权依据。
                long tokenPermVer = jwtUtil.getPermVer(authToken);

                AccountSnapshot authState = evaConfig.getTenant().isSchemaMode()
                        ? tenantAuthRoutingService.execute(tenantId, () -> accountQuery.getAccountState(uid))
                        : accountQuery.getAccountState(uid);

                // 账号已不存在时中止认证
                if (authState == null) {
                    ResponseUtil.write(request, response, Response.failure(AuthCodes.LOGIN_EXPIRED));
                    return;
                }

                // 账号冻结后立即拒绝原有凭据
                if (FrozenEnumm.FROZEN == authState.getFrozen()) {
                    ResponseUtil.write(request, response, Response.failure(AuthCodes.ACCOUNT_LOCKED));
                    return;
                }

                // 租户冻结或过期时禁止继续访问业务接口
                if (evaConfig.isSaasMode() && isTenantUnavailable(authState)) {
                    ResponseUtil.write(request, response, Response.failure(AuthCodes.LOGIN_TENANT_AUTH_EXPIRED));
                    return;
                }

                // 校验权限版本号：不一致即要求重新登录
                long dbPermVer = authState.getPermVer() == null ? 0L : authState.getPermVer();

                // 权限版本已变更时拒绝使用旧令牌中的授权
                if (dbPermVer != tokenPermVer) {
                    log.warn("用户 {} 权限已变更, tokenPermVer={}, dbPermVer={}", account, tokenPermVer, dbPermVer);
                    ResponseUtil.write(request, response, Response.failure(AuthCodes.PERM_VER_CHANGED));
                    return;
                }

                CurrentUser currentUser = permissionContextService.buildUser(uid, tenantId, account, authState);
                List<Long> roleIds = currentUser.getRolesMap().keySet().stream().toList();

                // 除会话探测外，业务请求还需通过角色资源鉴权
                if (!sessionStatus && !resourceAuthorizationService.hasPermission(tenantId, roleIds, request.getMethod(), requestPath)) {
                    log.warn("用户 {} 无权访问: {} {}", account, request.getMethod(), requestPath);
                    ResponseUtil.write(request, response, Response.failure(AuthCodes.RESOURCE_FORBIDDEN));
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

                UserContext.runWith(currentUser, () -> {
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
     * 按冻结标识及授权期限判断租户是否仍可使用。
     */
    private boolean isTenantUnavailable(AccountSnapshot authState) {
        // 租户被冻结时立即判定不可访问
        if (FrozenEnumm.FROZEN == authState.getTenantFrozen()) {
            return true;
        }
        return authState.getTenantExpirationDate() != null
                && !authState.getTenantExpirationDate().after(new Date());
    }

    /**
     * 获取去除 context-path 后的请求路径。
     * 优先读取 Servlet 路径，必要时仅移除确切的应用上下文前缀。
     */
    private String resolveRequestPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();

        // 优先使用容器解析出的应用内路径
        if (StringUtils.hasText(servletPath)) {
            return servletPath;
        }
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();

        // 仅剥离真实上下文路径段，防止/api错误匹配/apix等相似前缀。
        if (StringUtils.hasText(contextPath) && null != requestUri
                && (requestUri.equals(contextPath) || requestUri.startsWith(contextPath + "/"))) {
            return requestUri.substring(contextPath.length());
        }
        return requestUri;
    }

}
