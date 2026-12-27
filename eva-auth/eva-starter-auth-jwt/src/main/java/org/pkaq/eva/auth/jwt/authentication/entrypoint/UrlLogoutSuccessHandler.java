package org.pkaq.eva.auth.jwt.authentication.entrypoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.auth.jwt.spi.ILoginAudit;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtCookies;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.auth.jwt.util.TokenUtils;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.util.ResponseUtil;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.stereotype.Component;

/**
 * 自定义注销成功处理器
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class UrlLogoutSuccessHandler implements LogoutSuccessHandler {

    // EVA 应用配置
    private final AuthConfig evaConfig;

    // 设备令牌缓存与撤销工具
    private final CacheTokenUtil tokenUtil;

    // 请求凭据读取工具
    private final TokenUtils requestTokenUtil;

    // JWT 签发与校验工具
    private final JwtUtil jwtUtil;

    // 登录审计日志服务
    private final ILoginAudit loginLogService;

    /**
     * 处理设备主动退出。
     * 核对当前通道凭据，撤销匹配会话并记录退出事件。
     */
    @Override
    public void onLogoutSuccess(HttpServletRequest httpServletRequest,
                                HttpServletResponse httpServletResponse,
                                Authentication authentication) throws IOException {

        String channel = TokenUtils.channel(httpServletRequest);
        // 浏览器认证端点优先使用 RT；轮换回包丢失时上一代 RT 只能撤销本设备。
        String currentToken = requestTokenUtil.getRefreshToken(httpServletRequest);

        // 首选退出凭据无效时尝试备用凭据
        if (!jwtUtil.valid(currentToken)) {
            currentToken = requestTokenUtil.getToken(httpServletRequest);
        }
        httpServletResponse.setHeader("Cache-Control", "no-store");

        // 没有可验证的退出凭据时终止撤销
        if (!jwtUtil.valid(currentToken)) {
            ResponseUtil.write(httpServletRequest, httpServletResponse, Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }
        String sessionId = jwtUtil.getSessionId(currentToken);
        long tenantId = jwtUtil.getTenantId(currentToken);
        long userId = jwtUtil.getUid(currentToken);
        String account = jwtUtil.getAccount(currentToken);
        boolean refresh = jwtUtil.isRefreshToken(currentToken);

        // 仅接受可定位会话的访问或刷新凭据
        if ((!refresh && !jwtUtil.isAccessToken(currentToken)) || sessionId == null) {
            ResponseUtil.write(httpServletRequest, httpServletResponse, Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }
        long revoked = tokenUtil.revoke(tenantId, userId, sessionId, channel, currentToken, refresh);

        // 凭据与当前会话不匹配时拒绝退出
        if (revoked < 0) {
            // 迟到的请求不能清除另一标签页刚轮换的 Cookie。
            ResponseUtil.write(httpServletRequest, httpServletResponse, HttpStatus.UNAUTHORIZED,
                    Response.failure(AuthCodes.LOGIN_EXPIRED));
            return;
        }

        // 网页端退出时清除浏览器认证凭据
        if ("web".equals(channel)) {
            JwtCookies.clear(httpServletRequest, httpServletResponse, evaConfig);
        }

        // 仅在实际撤销会话后写入退出日志
        if (revoked > 0) {
            loginLogService.saveLogout(httpServletRequest, tenantId, userId, account, sessionId, "USER_LOGOUT");
        }

        ResponseUtil.write(httpServletRequest, httpServletResponse,
                Response.success((Object) null, AuthCodes.LOGINOUT_SUCCESS));

    }
}
