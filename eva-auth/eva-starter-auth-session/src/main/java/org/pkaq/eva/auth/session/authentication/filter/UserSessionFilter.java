package org.pkaq.eva.auth.session.authentication.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Date;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.config.RegistrationPolicy;
import org.pkaq.eva.auth.session.model.SessionDecision;
import org.pkaq.eva.auth.session.model.SessionTransport;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.pkaq.eva.auth.spi.IAccountQuery;
import org.pkaq.eva.auth.spi.ITenantAuthRouter;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.util.ResponseUtil;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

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

    // EVA 应用配置
    private final AuthConfig evaConfig;

    // 设备会话存储服务
    private final IAuthSessionStore sessions;

    // 会话凭据的读取与签发组件
    private final SessionTransport transport;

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

    /**
     * 校验请求的登录身份。
     * 检查凭据、租户、权限版本和接口权限，在请求期间绑定用户上下文。
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = resolveRequestPath(request);
        boolean login = "/auth/login".equals(path);
        boolean nativeLogin = "/auth/native/login".equals(path);
        boolean registration = RegistrationPolicy.isPublicRequest(evaConfig, request.getMethod(), path);
        boolean management = "/auth/session".equals(path) || "/auth/logout".equals(path) || "/auth/rotate".equals(path);

        // 开放注册及非受管业务路径跳过会话过滤
        if (registration || !login && !nativeLogin && !management && !evaConfig.getAuth().matchSessionPath(path)) {
            chain.doFilter(request, response);
            return;
        }
        SessionTransport.Input input;
        try {
            input = transport.read(request);
        } catch (IllegalArgumentException failure) {
            ResponseUtil.write(request, response, HttpStatus.FORBIDDEN,
                    Response.failure(AuthCodes.RESOURCE_FORBIDDEN));
            return;
        }
        boolean headerChannel = SessionTransport.NATIVE.equals(input.channel());
        boolean invalidNative = (nativeLogin || headerChannel) && !transport.nativeRequest(request);
        boolean mixedLogin = nativeLogin && input.supplied() || login && headerChannel;
        boolean browserWrite = login || !nativeLogin && !headerChannel && input.supplied();

        // 拒绝混用认证通道或缺少可信来源的写请求
        if (invalidNative || mixedLogin || browserWrite && !transport.trustedWrite(request)) {
            ResponseUtil.write(request, response, HttpStatus.FORBIDDEN,
                    Response.failure(AuthCodes.RESOURCE_FORBIDDEN));
            return;
        }

        // 登录入口和未提供凭据的普通请求交由后续安全链处理
        if (login || nativeLogin || !input.supplied() && !management) {
            chain.doFilter(request, response);
            return;
        }

        // 缺少可解析的会话标识时拒绝认证
        if (input.key() == null) {
            ResponseUtil.write(request, response, HttpStatus.UNAUTHORIZED,
                    Response.failure(AuthCodes.LOGIN_EXPIRED));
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
            ResponseUtil.write(request, response, HttpStatus.SERVICE_UNAVAILABLE,
                    Response.failure(CommonCodes.SERVER_ERROR));
            return;
        }

        // 会话已失效时阻止恢复登录身份
        if (!decision.valid()) {
            ResponseUtil.write(request, response, HttpStatus.UNAUTHORIZED,
                    Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }
        var session = decision.session();
        long uid = session.userId();
        long tenantId = session.tenantId();

        // 租户库代次变化后不再接受旧会话
        if (evaConfig.getTenant().isSchemaMode()
                && tenantLoginResolver.resolveId(tenantId).schemaGeneration() != session.schemaGeneration()) {
            ResponseUtil.write(request, response, HttpStatus.UNAUTHORIZED,
                    Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }
        var state = evaConfig.getTenant().isSchemaMode()
                ? tenantAuthRoutingService.execute(tenantId, () -> accountQuery.getAccountState(uid))
                : accountQuery.getAccountState(uid);
        AuthCodes denied = null;

        // 账号不存在时将关联会话视为失效
        if (state == null) {
            denied = AuthCodes.LOGIN_EXPIRED;
        }
        // 已冻结的账号不能继续使用现有会话
        else if (FrozenEnumm.FROZEN == state.getFrozen()) {
            denied = AuthCodes.ACCOUNT_LOCKED;
        }
        // 拒绝已冻结或到期租户的会话
        else if (evaConfig.isSaasMode() && isTenantUnavailable(state)) {
            denied = AuthCodes.LOGIN_TENANT_AUTH_EXPIRED;
        }
        // 会话内权限版本落后时要求重新认证
        else if (session.permVer() != (state.getPermVer() == null ? 0L : state.getPermVer())) {
            denied = AuthCodes.PERM_VER_CHANGED;
        }

        // 账号状态校验未通过时返回对应拒绝原因
        if (denied != null) {
            ResponseUtil.write(request, response, HttpStatus.UNAUTHORIZED,
                    Response.failure(denied));
            return;
        }
        String account = session.profile().user().getAccount();
        CurrentUser currentUser = permissionContextService.buildUser(uid, tenantId, account, state);
        List<Long> roles = currentUser.getRolesMap().keySet().stream().toList();

        // 普通业务接口必须通过角色资源授权
        if (!management && !resourceAuthorizationService.hasPermission(tenantId, roles, request.getMethod(), path)) {
            ResponseUtil.write(request, response, Response.failure(AuthCodes.RESOURCE_FORBIDDEN));
            return;
        }
        // 仅对通过身份、租户和资源检查的请求续期。轮换操作自行校验并更新会话。
        if (!management || ("/auth/session".equals(path) && "GET".equals(request.getMethod()))) {
            try {
                decision = sessions.touch(input.key(), input.channel());
            } catch (DataAccessException unavailable) {
                ResponseUtil.write(request, response, HttpStatus.SERVICE_UNAVAILABLE,
                        Response.failure(CommonCodes.SERVER_ERROR));
                return;
            }

            // 会话已失效时阻止恢复登录身份
            if (!decision.valid()) {
                ResponseUtil.write(request, response, HttpStatus.UNAUTHORIZED,
                        Response.failure(AuthCodes.LOGIN_EXPIRED));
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
            UserContext.runWith(currentUser, () -> {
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
