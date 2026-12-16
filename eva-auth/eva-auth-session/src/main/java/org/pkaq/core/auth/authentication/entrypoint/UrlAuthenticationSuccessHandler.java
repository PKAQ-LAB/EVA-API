package org.pkaq.core.auth.authentication.entrypoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.authentication.domain.AccountDetails;
import org.pkaq.core.auth.spi.ILoginAudit;
import org.pkaq.core.auth.spi.ITenantIdentityResolver;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.constant.CommonConstant;
import org.pkaq.core.constant.PlatformCapabilities;
import org.pkaq.core.auth.spi.IAuthSessionStore;
import org.pkaq.core.auth.session.SessionRecord;
import org.pkaq.core.auth.session.SessionTransport;
import org.pkaq.web.core.client.ClientInfoResolver;
import org.pkaq.core.mvc.vo.AuthBootstrapResponse;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.auth.authentication.vo.LoginSuccessVo;
import org.pkaq.core.auth.authentication.vo.LoginUserInfoVo;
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

    private final EvaConfig evaConfig;
    private final ILoginAudit loginLogService;
    private final IAuthSessionStore sessions;
    private final ITenantIdentityResolver tenantLoginResolver;
    private final ClientInfoResolver clients;
    private final SessionTransport transport;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse httpServletResponse,
                                        Authentication authentication) throws IOException {
        var user = (AccountDetails) authentication.getPrincipal();
        var identity = tenantLoginResolver.resolveId(user.getTenantId());
        var profile = new SessionRecord.Profile(buildLoginUserInfo(user), clients.resolve(request));
        boolean nativeChannel = request.getRequestURI().endsWith("/auth/native/login");
        String channel = nativeChannel ? SessionTransport.NATIVE : SessionTransport.WEB;
        org.pkaq.core.auth.session.SessionDecision decision;
        try {
            decision = sessions.create(channel, identity.tenantId(), user.getId(),
                    user.getPermVer() == null ? 0L : user.getPermVer(), identity.schemaGeneration(), profile);
        } catch (org.springframework.dao.DataAccessException unavailable) {
            ResponseUtil.write(httpServletResponse, org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    Response.failure(CommonCodes.SERVER_ERROR));
            return;
        }
        if (!decision.valid()) {
            throw new IllegalStateException("会话创建未确认");
        }
        // 审计失败的登录不能把可用凭据交给客户端。
        try {
            loginLogService.saveSuccess(request, user.getTenantId(), user.getId(), user.getAccount(),
                    decision.session().id(), user.getProfileName());
        } catch (RuntimeException failure) {
            sessions.revoke(decision.issued(), channel);
            throw failure;
        }
        if (!nativeChannel) {
            transport.issue(httpServletResponse, decision);
        }
        httpServletResponse.setHeader("Cache-Control", "no-store");
        var loginSuccessVo = LoginSuccessVo.issued(decision, nativeChannel);
        ResponseUtil.write(httpServletResponse, AuthBootstrapResponse.fromSuccess(Response
                .success(loginSuccessVo, CommonCodes.LOGIN_SUCCESS_WELCOME, user.getName()),
                evaConfig.getResourcePermission().isEnable(), evaConfig.getDataPermission().isEnable()));
    }

    /**
     * 构造登录成功后返回的轻量用户信息。
     */
    private LoginUserInfoVo buildLoginUserInfo(AccountDetails user) {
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

    private Set<String> resolveCapabilities(AccountDetails user) {
        boolean platformAdministrator = evaConfig.isPlatformMode()
                && user.getTenantId() != null
                && user.getTenantId() == 0L
                && extractAuthorities(user).contains(CommonConstant.ADMIN_ROLE_NAME);
        return platformAdministrator ? Set.of(PlatformCapabilities.TENANT_INSPECT) : Set.of();
    }

    /**
     * 提取角色编码列表。
     */
    private List<String> extractAuthorities(AccountDetails user) {
        if (user.getAuthorities() == null) {
            return List.of();
        }
        return user.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }
}
