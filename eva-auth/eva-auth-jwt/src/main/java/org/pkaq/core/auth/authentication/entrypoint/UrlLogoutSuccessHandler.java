package org.pkaq.core.auth.authentication.entrypoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.util.CacheTokenUtil;
import org.pkaq.core.auth.spi.ILoginAudit;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.jwt.JwtUtil;
import org.pkaq.core.auth.util.JwtCookies;
import org.pkaq.core.auth.AuthCodes;
import org.pkaq.web.core.utils.ResponseUtil;
import org.pkaq.web.core.utils.TokenUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 自定义注销成功处理器
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class UrlLogoutSuccessHandler implements LogoutSuccessHandler {

    private final EvaConfig evaConfig;

    private final CacheTokenUtil tokenUtil;
    private final TokenUtils requestTokenUtil;
    private final JwtUtil jwtUtil;
    private final ILoginAudit loginLogService;

    @Override
    public void onLogoutSuccess(HttpServletRequest httpServletRequest,
                                HttpServletResponse httpServletResponse,
                                Authentication authentication) throws IOException {

        String channel = TokenUtils.channel(httpServletRequest);
        // 浏览器认证端点优先使用 RT；轮换回包丢失时上一代 RT 只能撤销本设备。
        String currentToken = requestTokenUtil.getRefreshToken(httpServletRequest);
        if (!jwtUtil.valid(currentToken)) {
            currentToken = requestTokenUtil.getToken(httpServletRequest);
        }
        httpServletResponse.setHeader("Cache-Control", "no-store");
        if (!jwtUtil.valid(currentToken)) {
            ResponseUtil.write(httpServletResponse, Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }
        String sessionId = jwtUtil.getSessionId(currentToken);
        long tenantId = jwtUtil.getTenantId(currentToken);
        long userId = jwtUtil.getUid(currentToken);
        String account = jwtUtil.getAccount(currentToken);
        boolean refresh = jwtUtil.isRefreshToken(currentToken);
        if ((!refresh && !jwtUtil.isAccessToken(currentToken)) || sessionId == null) {
            ResponseUtil.write(httpServletResponse, Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }
        long revoked = tokenUtil.revoke(tenantId, userId, sessionId, channel, currentToken, refresh);
        if (revoked < 0) {
            // 迟到的请求不能清除另一标签页刚轮换的 Cookie。
            ResponseUtil.write(httpServletResponse, org.springframework.http.HttpStatus.UNAUTHORIZED,
                    Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }
        if ("web".equals(channel)) {
            JwtCookies.clear(httpServletRequest, httpServletResponse, evaConfig);
        }
        if (revoked > 0) {
            loginLogService.saveLogout(httpServletRequest, tenantId, userId, account, sessionId, "USER_LOGOUT");
        }

        ResponseUtil.write(httpServletResponse, Response.success(null,
                CommonCodes.LOGINOUT_SUCCESS.getMsg(), CommonCodes.LOGINOUT_SUCCESS.getCode()));

    }
}
