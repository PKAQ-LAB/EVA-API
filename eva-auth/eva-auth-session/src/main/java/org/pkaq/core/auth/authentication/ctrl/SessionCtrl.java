package org.pkaq.core.auth.authentication.ctrl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.AuthCodes;
import org.pkaq.core.auth.spi.IAuthSessionStore;
import org.pkaq.core.auth.authentication.vo.LoginSuccessVo;
import org.pkaq.core.auth.session.SessionRecord;
import org.pkaq.core.auth.session.SessionTransport;
import org.pkaq.core.auth.spi.ILoginAudit;
import org.pkaq.core.mvc.vo.AuthBootstrapResponse;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.properties.EvaConfig;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 恢复、轮换和退出只处理当前设备，由安全过滤链提供可信身份。
 * @author PKAQ
 */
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

    /**
     * 返回过滤器校验并续期后的会话信息。
     * 返回当前有效身份、轮换安排和权限配置，禁止缓存。
     */
    @GetMapping("/auth/session")
    public Response<?> getSession(@RequestAttribute(SessionTransport.RECORD) SessionRecord record,
                                  HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return bootstrap(LoginSuccessVo.state(record));
    }

    /**
     * 已轮换的凭据失效，迟到响应不能改写新 Cookie。
     * 校验当前通道及凭据，按存储结果交付有效的新标识。
     */
    @PostMapping("/auth/rotate")
    public Response<?> rotateSession(@RequestAttribute(SessionTransport.RECORD) SessionRecord record,
                                     HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        var input = transport.read(request);
        var decision = sessions.rotate(input.key(), input.channel());

        // 无法轮换无效会话时返回认证失败
        if (!decision.valid()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return Response.failure(AuthCodes.LOGIN_EXPIRED);
        }
        boolean nativeChannel = SessionTransport.NATIVE.equals(input.channel());

        // 网页会话实际换号后才重写认证凭据
        if (!nativeChannel && decision.issued() != null) {
            transport.issue(response, decision);
        }
        return bootstrap(LoginSuccessVo.issued(decision, nativeChannel));
    }

    /**
     * 原子撤销成功后再执行审计与浏览器清理，避免并发请求复活会话。
     * 只处理当前有效凭据，按终端通道执行清理和退出审计。
     */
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
        return Response.failure("会话服务暂时不可用");
    }

    /**
     * 组装启动响应。
     * 把登录状态与资源、数据权限开关一并返回。
     */
    private Response<?> bootstrap(LoginSuccessVo data) {
        return AuthBootstrapResponse.fromSuccess(Response.success(data), config.getResourcePermission().isEnable(),
                config.getDataPermission().isEnable());
    }
}
