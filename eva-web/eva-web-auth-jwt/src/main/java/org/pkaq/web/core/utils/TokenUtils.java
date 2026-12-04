package org.pkaq.web.core.utils;

import org.pkaq.core.auth.util.JwtCookies;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;


/**
 * @author PKAQ
 */
@Component
public class TokenUtils {

    /**
     * 获取access token
     *
     * @param request
     * @return
     */
    public String getToken(HttpServletRequest request) {
        return this.getToken(request, JwtCookies.ACCESS_TOKEN_KEY);
    }

    /**
     * 获取refresh token
     *
     * @param request
     * @return
     */
    public String getRefreshToken(HttpServletRequest request) {
        return this.getToken(request, JwtCookies.REFRESH_TOKEN_KEY);
    }

    /** 浏览器使用 Cookie，原生调用在登录后使用 Authorization。 */
    public static String channel(HttpServletRequest request) {
        return request.getHeader("Authorization") == null ? "web" : "native";
    }

    /** 获取对应通道的凭据。
     *
     * @param request
     * @return
     */
    public String getToken(HttpServletRequest request, String tokenKey) {
        String header = request.getHeader("Authorization");
        String prefix = "Bearer ";
        if (header != null) {
            return header.startsWith(prefix) ? header.substring(prefix.length()).trim() : null;
        }
        String authToken = CookieUtils.getCookie(request, tokenKey);
        return authToken;
    }
}
