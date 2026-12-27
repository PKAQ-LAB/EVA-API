package org.pkaq.eva.auth.jwt.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Date;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.web.util.CookieUtils;

/**
 * 统一签发和清除 HttpOnly Cookie，刷新凭据只发送给认证端点。
 */
public final class JwtCookies {
    public static final String ACCESS_TOKEN_KEY = "access_token";
    public static final String REFRESH_TOKEN_KEY = "refresh_token";

    /**
     * 限制认证 Cookie 工具实例化。
     * 统一网页登录和退出时的凭据属性。
     */
    private JwtCookies() {}

    /**
     * 固定 Cookie 到期上限；服务端仍独立验证凭据期限。
     * 按令牌期限及安全配置分别写入访问和刷新 Cookie。
     */
    public static void write(HttpServletRequest request, HttpServletResponse response, AuthConfig config,
                             String access, String refresh, Date deadline) {
        int seconds = (int) Math.min(Integer.MAX_VALUE, Math.max(1, (deadline.getTime() - System.currentTimeMillis()) / 1000));
        set(response, config, ACCESS_TOKEN_KEY, access, seconds, "/");
        set(response, config, REFRESH_TOKEN_KEY, refresh, seconds, request.getContextPath() + "/auth");
    }

    /**
     * 使用签发时的域及路径清除当前浏览器凭据。
     * 使用与签发时匹配的路径和安全属性使 Cookie 过期。
     */
    public static void clear(HttpServletRequest request, HttpServletResponse response, AuthConfig config) {
        set(response, config, ACCESS_TOKEN_KEY, null, 0, "/");
        set(response, config, REFRESH_TOKEN_KEY, null, 0, request.getContextPath() + "/auth");
    }

    /**
     * 设置单项认证 Cookie。
     * 配置有效期、发送范围及脚本访问限制。
     */
    private static void set(HttpServletResponse response, AuthConfig config, String name, String value, int age, String path) {
        var cookie = config.getCookie();
        CookieUtils.addCookie(response, name, value, age, path, null, cookie.isSecure(), cookie.getSameSite());
    }
}
