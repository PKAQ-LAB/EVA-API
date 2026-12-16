package org.pkaq.core.auth.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.web.core.utils.CookieUtils;

import java.util.Date;

/** 统一签发和清除 HttpOnly Cookie，刷新凭据只发送给认证端点。 */
public final class JwtCookies {
    public static final String ACCESS_TOKEN_KEY = "access_token";
    public static final String REFRESH_TOKEN_KEY = "refresh_token";

    private JwtCookies() {}

    /** 固定 Cookie 到期上限；服务端仍独立验证凭据期限。 */
    public static void write(HttpServletRequest request, HttpServletResponse response, EvaConfig config,
                             String access, String refresh, Date deadline) {
        int seconds = (int) Math.min(Integer.MAX_VALUE, Math.max(1, (deadline.getTime() - System.currentTimeMillis()) / 1000));
        set(response, config, ACCESS_TOKEN_KEY, access, seconds, "/");
        set(response, config, REFRESH_TOKEN_KEY, refresh, seconds, request.getContextPath() + "/auth");
    }

    /** 使用签发时的域及路径清除当前浏览器凭据。 */
    public static void clear(HttpServletRequest request, HttpServletResponse response, EvaConfig config) {
        set(response, config, ACCESS_TOKEN_KEY, null, 0, "/");
        set(response, config, REFRESH_TOKEN_KEY, null, 0, request.getContextPath() + "/auth");
    }

    private static void set(HttpServletResponse response, EvaConfig config, String name, String value, int age, String path) {
        var cookie = config.getCookie();
        CookieUtils.addCookie(response, name, value, age, path, null, cookie.isSecure(), cookie.getSameSite());
    }
}
