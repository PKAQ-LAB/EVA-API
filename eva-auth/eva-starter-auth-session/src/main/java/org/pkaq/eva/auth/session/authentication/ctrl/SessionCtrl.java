package org.pkaq.eva.auth.session.authentication.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.eva.auth.session.authentication.vo.LoginSuccessVo;
import org.pkaq.eva.auth.session.model.SessionRecord;
import org.pkaq.eva.auth.session.model.SessionTransport;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.pkaq.eva.auth.session.spi.ILoginAudit;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.mvc.vo.AuthBootstrapResponse;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "设备会话", description = "管理当前设备的会话恢复、凭据轮换与退出登录")
@RestController
@RequiredArgsConstructor
public class SessionCtrl {
    // 设备会话存储服务
    private final IAuthSessionStore sessions;

    // 会话凭据的读取与签发组件
    private final SessionTransport transport;

    // EVA 应用配置
    private final EvaConfig config;

    // 登录审计记录接口
    private final ILoginAudit audits;

    @Operation(summary = "恢复当前会话", description = "核对设备会话与请求身份，返回本次授权和轮换安排")
    @GetMapping("/auth/session")
    public Response<?> getSession(@RequestAttribute(SessionTransport.RECORD) SessionRecord record,
                                  HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");

        // 会话与当前请求身份不符时禁止返回用户资料
        if (!matchesIdentity(record)) {
            return expired(response);
        }
        return bootstrap(LoginSuccessVo.state(record));
    }

    @Operation(summary = "轮换当前设备凭据", description = "核对轮换前后的会话归属，按通道交付新凭据和本次授权")
    @PostMapping("/auth/rotate")
    public Response<?> rotateSession(@RequestAttribute(SessionTransport.RECORD) SessionRecord record,
                                     HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");

        // 身份不符时不得触发存储中的凭据变更
        if (!matchesIdentity(record)) {
            return expired(response);
        }
        var input = transport.read(request);
        var decision = sessions.rotate(input.key(), input.channel());

        // 只有同一设备、登录身份和授权版本的轮换结果才可签发给客户端
        if (!decision.valid() || !matchesIdentity(decision.session()) || !record.id().equals(decision.session().id())
                || record.permVer() != decision.session().permVer()
                || record.schemaGeneration() != decision.session().schemaGeneration()) {
            return expired(response);
        }
        boolean nativeChannel = SessionTransport.NATIVE.equals(input.channel());

        // 网页会话实际换号后才重写认证凭据
        if (!nativeChannel && decision.issued() != null) {
            transport.issue(response, decision);
        }
        return bootstrap(LoginSuccessVo.issued(decision, nativeChannel));
    }

    @Operation(summary = "退出当前设备", description = "撤销当前凭据后按通道清理浏览器会话并记录退出审计")
    @PostMapping("/auth/logout")
    public Response<?> logout(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        var input = transport.read(request);
        var record = input.key() == null ? null : sessions.revoke(input.key(), input.channel());

        // 找不到当前会话时拒绝退出请求
        if (record == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return Response.failure(AuthCodes.LOGIN_EXPIRED);
        }

        // 网页退出成功后清理认证凭据
        if (SessionTransport.WEB.equals(input.channel())) {
            transport.clear(response);
        }
        audits.saveLogout(request, record.tenantId(), record.userId(), record.profile().user().getAccount(),
                record.id(), "USER_LOGOUT");
        return Response.success();
    }

    /**
     * 存储暂不可用与未登录使用不同的 HTTP 状态。
     * 返回可重试的服务错误，避免误判账号已失效。
     */
    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public Response<?> unavailable() {
        return Response.failure(AuthCodes.SESSION_UNAVAILABLE);
    }

    /**
     * 校验会话归属。
     * 请求、会话及展示资料必须属于同一用户，且会话租户必须与请求一致。
     */
    private boolean matchesIdentity(SessionRecord record) {
        var user = UserContext.currentOrNull();
        return null != user && user.getUserId() > 0L && user.getUserId() == record.userId()
                && user.getTenantId() >= 0L && user.getTenantId() == record.tenantId()
                && null != record.id() && null != record.profile() && null != record.profile().user()
                && Long.valueOf(record.userId()).equals(record.profile().user().getId());
    }

    /**
     * 拒绝已失效或身份不符的会话。
     * 保持浏览器现有凭据不变，避免迟到的响应影响新登录。
     */
    private Response<?> expired(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        return Response.failure(AuthCodes.LOGIN_EXPIRED);
    }

    /**
     * 组装当前请求的启动响应。
     * 复制登录资料并以本次认证结果填充角色和能力，避免旧授权回流或改写存储快照。
     */
    private Response<?> bootstrap(LoginSuccessVo data) {
        LoginUserInfoVo info = new LoginUserInfoVo();
        BeanUtils.copyProperties(data.userInfo(), info, "authorities", "capabilities");
        info.setAuthorities(Arrays.asList(UserContext.getUserRoles()));
        Set<String> capabilities = UserContext.current().getCapabilities();
        info.setCapabilities(null == capabilities ? Set.of() : Set.copyOf(capabilities));
        var result = new LoginSuccessVo(info, data.generation(), data.rotateAt(), data.sessionToken());
        return AuthBootstrapResponse.fromSuccess(Response.success(result),
                config.getResourcePermission().isEnable(), config.getDataPermission().isEnable());
    }
}
