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
    private final IAuthSessionStore sessions;
    private final SessionTransport transport;
    private final EvaConfig config;
    private final ILoginAudit audits;

    /** 返回过滤器校验并续期后的会话信息。 */
    @GetMapping("/auth/session")
    public Response<?> getSession(@RequestAttribute(SessionTransport.RECORD) SessionRecord record,
                                  HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return bootstrap(LoginSuccessVo.state(record));
    }

    /** 已轮换的凭据失效，迟到响应不能改写新 Cookie。 */
    @PostMapping("/auth/rotate")
    public Response<?> rotateSession(@RequestAttribute(SessionTransport.RECORD) SessionRecord record,
                                     HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        var input = transport.read(request);
        var decision = sessions.rotate(input.key(), input.channel());
        if (!decision.valid()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return Response.failure(AuthCodes.LOGIN_EXPIRED);
        }
        boolean nativeChannel = SessionTransport.NATIVE.equals(input.channel());
        if (!nativeChannel && decision.issued() != null) {
            transport.issue(response, decision);
        }
        return bootstrap(LoginSuccessVo.issued(decision, nativeChannel));
    }

    /** 原子撤销成功后再执行审计与浏览器清理，避免并发请求复活会话。 */
    @PostMapping("/auth/logout")
    public Response<?> logout(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        var input = transport.read(request);
        var record = input.key() == null ? null : sessions.revoke(input.key(), input.channel());
        if (record == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return Response.failure(AuthCodes.LOGIN_EXPIRED);
        }
        if (SessionTransport.WEB.equals(input.channel())) {
            transport.clear(response);
        }
        audits.saveLogout(request, record.tenantId(), record.userId(), record.profile().user().getAccount(),
                record.id(), "USER_LOGOUT");
        return Response.success();
    }

    /** 存储暂不可用与未登录使用不同的 HTTP 状态。 */
    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public Response<?> unavailable() {
        return Response.failure("会话服务暂时不可用");
    }

    private Response<?> bootstrap(LoginSuccessVo data) {
        return AuthBootstrapResponse.fromSuccess(Response.success(data), config.getResourcePermission().isEnable(),
                config.getDataPermission().isEnable());
    }
}
