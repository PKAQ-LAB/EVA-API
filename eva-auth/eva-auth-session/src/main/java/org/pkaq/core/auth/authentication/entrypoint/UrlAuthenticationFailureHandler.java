package org.pkaq.core.auth.authentication.entrypoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.AuthCodes;
import org.pkaq.core.auth.spi.ILoginAudit;
import org.pkaq.core.codes.BizCode;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.web.core.utils.ResponseUtil;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 自定义登录失败处理器
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class UrlAuthenticationFailureHandler implements AuthenticationFailureHandler {

    // 登录审计日志服务
    private final ILoginAudit loginLogService;

    /**
     * 处理登录失败。
     * 记录失败审计并向调用方返回相应认证错误。
     */
    @Override
    public void onAuthenticationFailure(HttpServletRequest httpServletRequest,
                                        HttpServletResponse httpServletResponse,
                                        AuthenticationException e) throws IOException {

        BizCode bizcode = AuthCodes.LOGIN_FAILED;

        // 凭据不匹配时统一返回账号或密码错误
        if (e instanceof BadCredentialsException) {
            bizcode = AuthCodes.ACCOUNT_OR_PWD_ERROR;
        }

        loginLogService.saveFailure(httpServletRequest, bizcode.getMsg());

        ResponseUtil.write(httpServletResponse, Response.failure(bizcode.getCode(), bizcode.getMsg()));
    }
}
