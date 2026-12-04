package org.pkaq.core.auth.authentication.filter;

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
import org.pkaq.core.auth.spi.ITenantAuthRouter;
import org.pkaq.core.auth.spi.ITenantIdentityResolver;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.enums.FrozenEnumm;
import org.pkaq.core.exception.BizException;
import org.pkaq.core.auth.spi.IAuthSessionStore;
import org.pkaq.core.auth.session.SessionDecision;
import org.pkaq.core.auth.session.SessionTransport;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.threaduser.ThreadUser;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.pkaq.core.util.StrUtils;
import org.pkaq.web.core.utils.ResponseUtil;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Date;
import java.util.List;

/**
 * 认证设备会话，复核可信身份、权限版本及请求资源权限。
 *
 * @author PKAQ
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(200)
public class UserSessionFilter extends OncePerRequestFilter {

    private final EvaConfig evaConfig;
    private final IAuthSessionStore sessions;
    private final SessionTransport transport;
    private final IAccountQuery accountQuery;
    private final ResourceAuthorizationService resourceAuthorizationService;
    private final ITenantIdentityResolver tenantLoginResolver;
    private final ITenantAuthRouter tenantAuthRoutingService;
    private final AuthPermissionContextService permissionContextService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = resolveRequestPath(request);
        boolean login = "/auth/login".equals(path);
        boolean nativeLogin = "/auth/native/login".equals(path);
        boolean registration = RegistrationPolicy.isPublicRequest(evaConfig, request.getMethod(), path);
        boolean management = "/auth/session".equals(path) || "/auth/logout".equals(path) || "/auth/rotate".equals(path);
        if (registration || !login && !nativeLogin && !management && !evaConfig.getAuth().matchSessionPath(path)) {
            chain.doFilter(request, response);
            return;
        }
        SessionTransport.Input input;
        try {
            input = transport.read(request);
        } catch (IllegalArgumentException failure) {
            ResponseUtil.write(response, HttpStatus.FORBIDDEN, Response.failure(AuthCodes.RESOURCE_FORBIDDEN));
            return;
        }
        boolean headerChannel = SessionTransport.NATIVE.equals(input.channel());
        boolean invalidNative = (nativeLogin || headerChannel) && !transport.nativeRequest(request);
        boolean mixedLogin = nativeLogin && input.supplied() || login && headerChannel;
        boolean browserWrite = login || !nativeLogin && !headerChannel && input.supplied();
        if (invalidNative || mixedLogin || browserWrite && !transport.trustedWrite(request)) {
            ResponseUtil.write(response, HttpStatus.FORBIDDEN, Response.failure(AuthCodes.RESOURCE_FORBIDDEN));
            return;
        }
        if (login || nativeLogin || !input.supplied() && !management) {
            chain.doFilter(request, response);
            return;
        }
        if (input.key() == null) {
            ResponseUtil.write(response, HttpStatus.UNAUTHORIZED, Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }
        // 退出在控制器内校验并删除当前凭据，不提前刷新空闲期限。
        if ("POST".equals(request.getMethod()) && "/auth/logout".equals(path)) {
            chain.doFilter(request, response);
            return;
        }
        SessionDecision decision;
        try {
            decision = sessions.read(input.key(), input.channel());
        } catch (DataAccessException unavailable) {
            ResponseUtil.write(response, HttpStatus.SERVICE_UNAVAILABLE, Response.failure(CommonCodes.SERVER_ERROR));
            return;
        }
        if (!decision.valid()) {
            ResponseUtil.write(response, HttpStatus.UNAUTHORIZED, Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }
        var session = decision.session();
        long uid = session.userId();
        long tenantId = session.tenantId();
        if (evaConfig.getTenant().isSchemaMode()
                && tenantLoginResolver.resolveId(tenantId).schemaGeneration() != session.schemaGeneration()) {
            ResponseUtil.write(response, HttpStatus.UNAUTHORIZED, Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }
        var state = evaConfig.getTenant().isSchemaMode()
                ? tenantAuthRoutingService.execute(tenantId, () -> accountQuery.getAccountState(uid))
                : accountQuery.getAccountState(uid);
        AuthCodes denied = null;
        if (state == null) {
            denied = AuthCodes.LOGIN_EXPIRED;
        } else if (FrozenEnumm.FROZEN == state.getFrozen()) {
            denied = AuthCodes.ACCOUNT_LOCKED;
        } else if (evaConfig.isSaasMode() && isTenantUnavailable(state)) {
            denied = AuthCodes.LOGIN_TENANT_AUTH_EXPIRED;
        } else if (session.permVer() != (state.getPermVer() == null ? 0L : state.getPermVer())) {
            denied = AuthCodes.PERM_VER_CHANGED;
        }
        if (denied != null) {
            ResponseUtil.write(response, HttpStatus.UNAUTHORIZED, Response.failure(denied));
            return;
        }
        String account = session.profile().user().getAccount();
        ThreadUser currentUser = permissionContextService.buildUser(uid, tenantId, account, state);
        List<Long> roles = currentUser.getRolesMap().keySet().stream().toList();
        if (!management && !resourceAuthorizationService.hasPermission(tenantId, roles, request.getMethod(), path)) {
            ResponseUtil.write(response, Response.failure(AuthCodes.RESOURCE_FORBIDDEN));
            return;
        }
        // 仅对通过身份、租户和资源检查的请求续期。轮换操作自行校验并更新会话。
        if (!management || ("/auth/session".equals(path) && "GET".equals(request.getMethod()))) {
            try {
                decision = sessions.touch(input.key(), input.channel());
            } catch (DataAccessException unavailable) {
                ResponseUtil.write(response, HttpStatus.SERVICE_UNAVAILABLE, Response.failure(CommonCodes.SERVER_ERROR));
                return;
            }
            if (!decision.valid()) {
                ResponseUtil.write(response, HttpStatus.UNAUTHORIZED, Response.failure(AuthCodes.LOGIN_EXPIRED));
                return;
            }
            session = decision.session();
        }
        var authorities = roles.stream().map(id -> new SimpleGrantedAuthority("ROLE_" + id)).toList();
        var authentication = new UsernamePasswordAuthenticationToken(account, null, authorities);
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        request.setAttribute(SessionTransport.RECORD, session);
        request.setAttribute(SessionTransport.SESSION_ID, session.id());
        SecurityContextHolder.setContext(context);
        try {
            ThreadUserHelper.runWithUser(currentUser, () -> {
                try {
                    chain.doFilter(request, response);
                } catch (IOException | ServletException failure) {
                    throw new BizException(CommonCodes.SERVER_ERROR);
                }
            });
        } finally {
            SecurityContextHolder.clearContext();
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
