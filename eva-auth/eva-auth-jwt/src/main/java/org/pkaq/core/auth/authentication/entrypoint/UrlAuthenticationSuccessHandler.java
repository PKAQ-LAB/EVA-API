package org.pkaq.core.auth.authentication.entrypoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.authentication.domain.JwtUserDetail;
import org.pkaq.core.auth.spi.ILoginAudit;
import org.pkaq.core.auth.util.CacheTokenUtil;
import org.pkaq.core.auth.tenant.TenantLoginIdentity;
import org.pkaq.core.auth.spi.ITenantIdentityResolver;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.constant.CommonConstant;
import org.pkaq.core.constant.PlatformCapabilities;
import org.pkaq.core.jwt.JwtUtil;
import org.pkaq.core.mvc.vo.AuthBootstrapResponse;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.auth.authentication.vo.LoginSuccessVo;
import org.pkaq.core.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.core.auth.util.JwtCookies;
import org.pkaq.web.core.utils.ResponseUtil;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.Set;

/**
 * 自定义登录成功处理器
 */
@Component
@RequiredArgsConstructor
public class UrlAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final JwtUtil jwtUtil;

    private final EvaConfig evaConfig;

    private final ILoginAudit loginLogService;

    private final CacheTokenUtil tokenUtil;
    private final ITenantIdentityResolver tenantLoginResolver;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse httpServletResponse,
                                        Authentication authentication) throws IOException {
        boolean nativeClient = request.getRequestURI().equals(request.getContextPath() + "/auth/native/login");
        writeLoginSuccess(request, httpServletResponse, authentication, nativeClient);
    }

    /** 供业务登录接口在完成认证后签发原生客户端会话。 */
    public void onNativeAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                              Authentication authentication) throws IOException {
        writeLoginSuccess(request, response, authentication, true);
    }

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
        if (nativeClient) {
            loginSuccessVo.setAccessToken(access_token);
            loginSuccessVo.setRefreshToken(refresh_token);
        } else {
            JwtCookies.write(request, httpServletResponse, evaConfig, access_token, refresh_token,
                    jwtUtil.getExpirationDateFromToken(refresh_token));
        }

        loginLogService.saveSuccess(request, user.getTenantId(), user.getId(), user.getAccount(),
                sessionId, user.getProfileName());

        ResponseUtil.write(httpServletResponse, AuthBootstrapResponse.fromSuccess(Response
                .success(loginSuccessVo, CommonCodes.LOGIN_SUCCESS_WELCOME, user.getName()),
                evaConfig.getResourcePermission().isEnable(), evaConfig.getDataPermission().isEnable()));
    }

    /**
     * 构造登录成功后返回的轻量用户信息。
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

    private Set<String> resolveCapabilities(JwtUserDetail user) {
        boolean platformAdministrator = evaConfig.isPlatformMode()
                && user.getTenantId() != null
                && user.getTenantId() == 0L
                && extractAuthorities(user).contains(CommonConstant.ADMIN_ROLE_NAME);
        return platformAdministrator ? Set.of(PlatformCapabilities.TENANT_INSPECT) : Set.of();
    }

    /**
     * 提取角色编码列表。
     */
    private List<String> extractAuthorities(JwtUserDetail user) {
        if (user.getAuthorities() == null) {
            return List.of();
        }
        return user.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }
}
