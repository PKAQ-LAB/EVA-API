package org.pkaq.eva.auth.jwt.authentication.entrypoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.constant.AccessConstants;
import org.pkaq.eva.access.constant.PlatformCapabilities;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.eva.auth.jwt.authentication.domain.JwtUserDetail;
import org.pkaq.eva.auth.jwt.authentication.vo.LoginSuccessVo;
import org.pkaq.eva.auth.jwt.spi.ILoginAudit;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtCookies;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.tenant.TenantLoginIdentity;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.mvc.vo.AuthBootstrapResponse;
import org.pkaq.eva.web.util.ResponseUtil;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

/**
 * 自定义登录成功处理器
 */
@Component
@RequiredArgsConstructor
public class UrlAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    // JWT 签发与校验工具
    private final JwtUtil jwtUtil;

    // EVA 应用配置
    private final AuthConfig evaConfig;

    // 登录审计日志服务
    private final ILoginAudit loginLogService;

    // 设备令牌缓存与撤销工具
    private final CacheTokenUtil tokenUtil;

    // 登录租户身份解析器
    private final ITenantIdentityResolver tenantLoginResolver;

    /**
     * 处理网页登录成功。
     * 建立浏览器身份并输出受保护的登录结果。
     */
    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse httpServletResponse,
                                        Authentication authentication) throws IOException {
        boolean nativeClient = request.getRequestURI().equals(request.getContextPath() + "/auth/native/login");
        writeLoginSuccess(request, httpServletResponse, authentication, nativeClient);
    }

    /**
     * 供业务登录接口在完成认证后签发原生客户端会话。
     * 按原生通道签发凭据，使终端可独立维护本次登录。
     */
    public void onNativeAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                              Authentication authentication) throws IOException {
        writeLoginSuccess(request, response, authentication, true);
    }

    /**
     * 输出登录成功结果。
     * 按客户端通道交付凭据及用户资料，同时记录成功审计。
     */
    private void writeLoginSuccess(HttpServletRequest request, HttpServletResponse httpServletResponse,
                                   Authentication authentication, boolean nativeClient) throws IOException {
        //表单输入的用户名
        JwtUserDetail user = (JwtUserDetail) authentication.getPrincipal();
        // 签发 access_token -> ALPHA（含角色ID和权限版本号）
        long permVer = user.getPermVer() != null ? user.getPermVer() : 0L;
        TenantLoginIdentity tenantIdentity = tenantLoginResolver.resolveId(user.getTenantId());
        String sessionId = jwtUtil.newSessionId();
        String access_token = jwtUtil.build(jwtUtil.jwtConfig().getAlphaTtl(),
                user.getId(), user.getAccount(), user.getRoleIds(), permVer,
                tenantIdentity.tenantId(), tenantIdentity.schemaGeneration(), sessionId);
        // 签发 refresh_token -> BRAVO（含角色ID和权限版本号）
        String refresh_token = jwtUtil.buildRefreshToken(jwtUtil.jwtConfig().getBravoTtl(),
                user.getId(), user.getAccount(), user.getRoleIds(), permVer,
                tenantIdentity.tenantId(), tenantIdentity.schemaGeneration(), sessionId);

        tokenUtil.saveToken(tenantIdentity.tenantId(), user.getId(), sessionId,
                tokenUtil.buildCacheValue(request, user.getId(), access_token, refresh_token, nativeClient));
        httpServletResponse.setHeader("Cache-Control", "no-store");
        LoginSuccessVo loginSuccessVo = new LoginSuccessVo();
        loginSuccessVo.setUserInfo(buildLoginUserInfo(user));

        // 仅原生登录向响应体写入令牌
        if (nativeClient) {
            loginSuccessVo.setAccessToken(access_token);
            loginSuccessVo.setRefreshToken(refresh_token);
        } else {
            JwtCookies.write(request, httpServletResponse, evaConfig, access_token, refresh_token,
                    jwtUtil.getExpirationDateFromToken(refresh_token));
        }

        loginLogService.saveSuccess(request, user.getTenantId(), user.getId(), user.getAccount(),
                sessionId, user.getProfileName());

        ResponseUtil.write(request, httpServletResponse, AuthBootstrapResponse.fromSuccess(Response
                .success(loginSuccessVo, AuthCodes.LOGIN_SUCCESS_WELCOME, user.getName()),
                evaConfig.getResourcePermission().isEnable(), evaConfig.getDataPermission().isEnable()));
    }

    /**
     * 构造登录成功后返回的轻量用户信息。
     * 提取账号、姓名、部门、角色及可用功能供页面初始化。
     */
    private LoginUserInfoVo buildLoginUserInfo(JwtUserDetail user) {
        LoginUserInfoVo userInfo = new LoginUserInfoVo();
        userInfo.setId(user.getId());
        userInfo.setAccount(user.getAccount());
        userInfo.setUsername(user.getUsername());
        userInfo.setDeptId(user.getDeptId());
        userInfo.setDeptName(user.getDeptName());
        userInfo.setName(user.getName());
        userInfo.setNickName(user.getNickName());
        userInfo.setAuthorities(extractAuthorities(user));
        userInfo.setCapabilities(resolveCapabilities(user));
        return userInfo;
    }

    /**
     * 确定用户可使用的功能。
     * 结合用户身份与当前系统配置整理功能标记。
     */
    private Set<String> resolveCapabilities(JwtUserDetail user) {
        boolean platformAdministrator = evaConfig.isPlatformMode()
                && user.getTenantId() != null
                && user.getTenantId() == 0L
                && extractAuthorities(user).contains(AccessConstants.ADMIN_ROLE_NAME);
        return platformAdministrator ? Set.of(PlatformCapabilities.TENANT_INSPECT) : Set.of();
    }

    /**
     * 提取角色编码列表。
     * 将安全框架授权集合转换为客户端使用的角色列表。
     */
    private List<String> extractAuthorities(JwtUserDetail user) {
        // 身份未携带授权时返回空权限集合
        if (user.getAuthorities() == null) {
            return List.of();
        }
        return user.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }
}
