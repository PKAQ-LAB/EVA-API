package org.pkaq.eva.auth.jwt.authentication.ctrl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Date;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtCookies;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.auth.jwt.util.TokenUtils;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.IAccountQuery;
import org.pkaq.eva.auth.spi.ITenantAuthRouter;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.auth.spi.model.RoleSnapshot;
import org.pkaq.eva.auth.tenant.TenantLoginIdentity;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.mvc.vo.AuthBootstrapResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Token控制器
 *
 * @author PKAQ
 */
@RestController
@RequiredArgsConstructor
public class TokenCtrl {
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

    // 登录租户身份解析器
    private final ITenantIdentityResolver tenantLoginResolver;

    // 租户认证查询路由服务
    private final ITenantAuthRouter tenantAuthRoutingService;

    // 认证用户权限上下文构建服务
    private final AuthPermissionContextService permissionContextService;

    /**
     * 仅当前设备有效的 RT 可以续签，首次登录确定的到期时间保持固定。
     * 核实权限版本、会话与通道，保留首次登录确定的长期到期时间。
     */
    @PostMapping("/auth/getAlpha")
    public Response<Object> refreshToken(HttpServletRequest request, HttpServletResponse response) {
        String refreshTk = tokenUtil.getRefreshToken(request);
        String channel = TokenUtils.channel(request);
        response.setHeader("Cache-Control", "no-store");
        // 验证 refresh token 是否有效(合法/未过期)
        var tokenStatus = jwtUtil.valid(refreshTk) && jwtUtil.isRefreshToken(refreshTk);

        // refresh token 过期/无效, 重新登录
        if (!tokenStatus) {
            AuthCodes.LOGIN_EXPIRED.newException(AuthenticationException.class);
        }

        // 获取当前用户信息
        long uid = jwtUtil.getUid(refreshTk);
        long tenantId = jwtUtil.getTenantId(refreshTk);
        String account = jwtUtil.getAccount(refreshTk);
        String oldSessionId = jwtUtil.getSessionId(refreshTk);
        long tokenPermVer = jwtUtil.getPermVer(refreshTk);

        // 权限版本号校验
        TenantLoginIdentity tenantIdentity = tenantLoginResolver.resolveId(tenantId);

        // 租户库代次变化后旧凭据不得续签
        if (tenantIdentity.schemaGeneration() != jwtUtil.getSchemaGeneration(refreshTk)) {
            AuthCodes.LOGIN_EXPIRED.newException(AuthenticationException.class);
        }
        AccountSnapshot authState = tenantAuthRoutingService.execute(tenantId,
                () -> accountQuery.getAccountState(uid));

        // 账号或租户不可用时禁止刷新
        if (!isAuthStateAvailable(authState)) {
            AuthCodes.LOGIN_EXPIRED.newException(AuthenticationException.class);
        }

        // 原会话缺失或已失效时拒绝换发令牌
        if (oldSessionId == null || oldSessionId.isBlank()
                || !(cacheTokenUtil.getToken(tenantId, uid, oldSessionId) instanceof Map<?, ?> session)
                || !channel.equals(session.get("channel"))) {
            AuthCodes.LOGIN_EXPIRED.newException(AuthenticationException.class);
        }
        long dbPermVer = authState.getPermVer() == null ? 0L : authState.getPermVer();

        // 权限已更新时拒绝沿用旧授权快照
        if (dbPermVer != tokenPermVer) {
            AuthCodes.PERM_VER_CHANGED.newException(AuthenticationException.class);
        }

        var roleIds = permissionContextService.findRoles(uid, tenantId).stream().map(RoleSnapshot::getId).toList();
        Date deadline = jwtUtil.getExpirationDateFromToken(refreshTk);
        long now = System.currentTimeMillis();

        // 首次登录的绝对有效期届满后禁止续期
        if (deadline == null || deadline.getTime() <= now) {
            AuthCodes.LOGIN_EXPIRED.newException(AuthenticationException.class);
        }
        Date accessDeadline = new Date(Math.min(deadline.getTime(), now + jwtUtil.jwtConfig().getAlphaTtl()));
        String access = jwtUtil.signUntil(accessDeadline, uid, account, roleIds, dbPermVer,
                tenantId, tenantIdentity.schemaGeneration(), oldSessionId, "access");
        String refresh = jwtUtil.signUntil(deadline, uid, account, roleIds, dbPermVer,
                tenantId, tenantIdentity.schemaGeneration(), oldSessionId, "refresh");

        // 并发刷新未取得换发权时返回冲突，避免重复签发
        if (!cacheTokenUtil.rotate(tenantId, uid, oldSessionId, channel, refreshTk, access, refresh)) {
            // 并发请求的失败响应不能清除另一请求刚设置的 Cookie。
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            return Response.failure(AuthCodes.LOGIN_EXPIRED);
        }

        // 仅原生客户端通过响应体接收新凭据
        if ("native".equals(channel)) {
            return Response.success(Map.of(JwtCookies.ACCESS_TOKEN_KEY, access, JwtCookies.REFRESH_TOKEN_KEY, refresh));
        }
        JwtCookies.write(request, response, evaConfig, access, refresh, deadline);
        return Response.success();
    }

    /**
     * 以本次请求经过授权的身份恢复前端状态。
     * 从请求身份提取用户资料及权限开关，禁止缓存响应。
     */
    @GetMapping("/auth/session")
    public Response<?> getSession(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        var user = UserContext.currentOrNull();

        // 未建立登录身份时返回会话失效
        if (user == null) {
            return Response.failure(AuthCodes.LOGIN_EXPIRED);
        }
        LoginUserInfoVo info = new LoginUserInfoVo();
        info.setId(user.getUserId());
        info.setAccount(user.getAccount());
        info.setUsername(user.getAccount());
        info.setName(user.getName());
        info.setDeptId(user.getDeptId());
        info.setAuthorities(java.util.Arrays.asList(UserContext.getUserRoles()));
        info.setCapabilities(user.getCapabilities());
        return AuthBootstrapResponse.fromSuccess(Response.success(Map.of("user_info", info)),
                evaConfig.getResourcePermission().isEnable(), evaConfig.getDataPermission().isEnable());
    }

    /**
     * 判断刷新Token对应用户是否仍允许认证。
     * 排除不存在、被冻结或所属租户不可用的认证身份。
     */
    private boolean isAuthStateAvailable(AccountSnapshot authState) {
        // 无账号或账号冻结时不可认证
        if (authState == null || FrozenEnumm.FROZEN == authState.getFrozen()) {
            return false;
        }

        // 冻结租户下的账号不能续签
        if (FrozenEnumm.FROZEN == authState.getTenantFrozen()) {
            return false;
        }
        return authState.getTenantExpirationDate() == null || authState.getTenantExpirationDate().after(new Date());
    }
}
