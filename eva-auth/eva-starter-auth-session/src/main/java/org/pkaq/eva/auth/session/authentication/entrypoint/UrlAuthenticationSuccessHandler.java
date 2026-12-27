package org.pkaq.eva.auth.session.authentication.entrypoint;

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
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.authentication.domain.AccountDetails;
import org.pkaq.eva.auth.session.authentication.vo.LoginSuccessVo;
import org.pkaq.eva.auth.session.model.SessionDecision;
import org.pkaq.eva.auth.session.model.SessionRecord;
import org.pkaq.eva.auth.session.model.SessionTransport;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.pkaq.eva.auth.session.spi.ILoginAudit;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.client.ClientInfoResolver;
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

    // EVA 应用配置
    private final AuthConfig evaConfig;

    // 登录审计日志服务
    private final ILoginAudit loginLogService;

    // 设备会话存储服务
    private final IAuthSessionStore sessions;

    // 登录租户身份解析器
    private final ITenantIdentityResolver tenantLoginResolver;

    // 客户端设备信息解析器
    private final ClientInfoResolver clients;

    // 会话凭据的读取与签发组件
    private final SessionTransport transport;

    /**
     * 处理网页登录成功。
     * 建立浏览器身份并输出受保护的登录结果。
     */
    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse httpServletResponse,
                                        Authentication authentication) throws IOException {
        var user = (AccountDetails) authentication.getPrincipal();
        var identity = tenantLoginResolver.resolveId(user.getTenantId());
        var profile = new SessionRecord.Profile(buildLoginUserInfo(user), clients.resolve(request));
        boolean nativeChannel = request.getRequestURI().endsWith("/auth/native/login");
        String channel = nativeChannel ? SessionTransport.NATIVE : SessionTransport.WEB;
        SessionDecision decision;
        try {
            decision = sessions.create(channel, identity.tenantId(), user.getId(),
                    user.getPermVer() == null ? 0L : user.getPermVer(), identity.schemaGeneration(), profile);
        } catch (org.springframework.dao.DataAccessException unavailable) {
            ResponseUtil.write(request, httpServletResponse, org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    Response.failure(CommonCodes.SERVER_ERROR));
            return;
        }

        // 服务端未成功建立会话时终止登录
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

        // 仅网页登录通过浏览器凭据下发会话标识
        if (!nativeChannel) {
            transport.issue(httpServletResponse, decision);
        }
        httpServletResponse.setHeader("Cache-Control", "no-store");
        var loginSuccessVo = LoginSuccessVo.issued(decision, nativeChannel);
        ResponseUtil.write(request, httpServletResponse, AuthBootstrapResponse.fromSuccess(Response
                .success(loginSuccessVo, AuthCodes.LOGIN_SUCCESS_WELCOME, user.getName()),
                evaConfig.getResourcePermission().isEnable(), evaConfig.getDataPermission().isEnable()));
    }

    /**
     * 构造登录成功后返回的轻量用户信息。
     * 提取账号、姓名、部门、角色及可用功能供页面初始化。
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

    /**
     * 确定用户可使用的功能。
     * 结合用户身份与当前系统配置整理功能标记。
     */
    private Set<String> resolveCapabilities(AccountDetails user) {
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
    private List<String> extractAuthorities(AccountDetails user) {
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
