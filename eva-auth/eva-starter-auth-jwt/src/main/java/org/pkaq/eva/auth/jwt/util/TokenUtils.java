package org.pkaq.eva.auth.jwt.util;

import jakarta.servlet.http.HttpServletRequest;
import org.pkaq.eva.web.util.CookieUtils;
import org.springframework.stereotype.Component;


/**
 * 区分浏览器和原生请求，提取对应通道的认证凭据。
 * @author PKAQ
 */
@Component
public class TokenUtils {

    /**
     * 获取access token
     * 按请求通道从认证头或浏览器 Cookie 读取。
     *
     * @param request
     * @return
     */
    public String getToken(HttpServletRequest request) {
        return this.getToken(request, JwtCookies.ACCESS_TOKEN_KEY);
    }

    /**
     * 获取refresh token
     * 从相应通道读取用于续签或退出的凭据。
     *
     * @param request
     * @return
     */
    public String getRefreshToken(HttpServletRequest request) {
        return this.getToken(request, JwtCookies.REFRESH_TOKEN_KEY);
    }

    /**
     * 浏览器使用 Cookie，原生调用在登录后使用 Authorization。
     * 根据请求使用的凭据形式区分网页和原生客户端。
     */
    public static String channel(HttpServletRequest request) {
        return request.getHeader("Authorization") == null ? "web" : "native";
    }

    /**
     * 获取对应通道的凭据。
     * 按请求通道从认证头或浏览器 Cookie 读取。
     *
     * @param request
     * @return
     */
    public String getToken(HttpServletRequest request, String tokenKey) {
        String header = request.getHeader("Authorization");
        String prefix = "Bearer ";

        // 请求头存在时优先解析指定的认证格式
        if (header != null) {
            return header.startsWith(prefix) ? header.substring(prefix.length()).trim() : null;
        }
        String authToken = CookieUtils.getCookie(request, tokenKey);
        return authToken;
    }
}
