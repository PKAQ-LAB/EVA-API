package org.pkaq.eva.auth.authorization.entrypoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.util.ResponseUtil;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * 自定义权限不足处理器
 * AccessDeineHandler 用来解决认证过的用户访问无权限资源时的异常
 *
 * @author PKAQ
 */
@Component
public class UrlAccessDeniedHandler implements AccessDeniedHandler {

    /**
     * 处理已登录用户的访问拒绝。
     * 返回权限不足信息，避免客户端误当成登录失效。
     */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException e) throws IOException {

        ResponseUtil.write(request, response, Response
                .failure(CommonCodes.PERMISSION_DENY));
    }

}
