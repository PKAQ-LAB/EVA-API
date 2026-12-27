package org.pkaq.eva.auth.jwt.authentication.entrypoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.util.ResponseUtil;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * 鉴权失败时的响应
 * AuthenticationEntryPoint 用来解决匿名用户访问无权限资源时的异常
 *
 * @author PKAQ
 */
@Component
public class UnauthorizedHandler implements AuthenticationEntryPoint, Serializable {

    /**
     * 当访问的资源没有权限，会调用这里
     * 向客户端返回登录失效结果，区分身份缺失和资源拒绝。
     *
     * @param request       that resulted in an <code>AuthenticationException</code>
     * @param response      so that the user agent can begin authentication
     * @param authException that caused the invocation
     * @throws IOException
     */
    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setHeader("X-EVA-Auth-Rejected", "1");

        ResponseUtil.write(request, response, Response
                .failure(AuthCodes.LOGIN_EXPIRED));
    }
}
