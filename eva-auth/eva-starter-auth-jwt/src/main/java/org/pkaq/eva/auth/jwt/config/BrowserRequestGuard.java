package org.pkaq.eva.auth.jwt.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.pkaq.eva.auth.jwt.util.JwtCookies;
import org.pkaq.eva.web.util.CookieUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 浏览器自定义头配合精确 CORS 白名单，拒绝跨站表单发起的写操作和混用凭据。
 */
final class BrowserRequestGuard extends OncePerRequestFilter {
    private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    /**
     * 判断写请求是否缺少来源标记。
     * 网页登录或携带认证 Cookie 的非安全方法必须带约定请求头。
     */
    static boolean missingBrowserHeader(HttpServletRequest request) {
        // 安全读请求无需附加浏览器写入保护头
        if (SAFE.contains(request.getMethod())) {
            return false;
        }
        boolean browserLogin = request.getRequestURI().equals(request.getContextPath() + "/auth/login");
        return (browserLogin || hasAuthCookie(request)) && !"1".equals(request.getHeader("X-EVA-Request"));
    }

    /**
     * 检查浏览器凭据。
     * 识别访问或刷新 Cookie，决定是否启用网页请求保护。
     */
    private static boolean hasAuthCookie(HttpServletRequest request) {
        return CookieUtils.getCookie(request, JwtCookies.ACCESS_TOKEN_KEY) != null
                || CookieUtils.getCookie(request, JwtCookies.REFRESH_TOKEN_KEY) != null;
    }

    /**
     * 检查重名认证凭据。
     * 拒绝同一认证 Cookie 多次出现造成的取值歧义。
     */
    private static boolean ambiguousCookies(HttpServletRequest request) {
        var names = new java.util.HashSet<String>();

        // 仅在请求携带凭据时检查同名冲突
        if (request.getCookies() != null) {
            // 逐个检查认证相关的浏览器凭据
            for (Cookie cookie : request.getCookies()) {
                String name = cookie.getName();

                // 重复的认证凭据会导致身份歧义
                if ((JwtCookies.ACCESS_TOKEN_KEY.equals(name) || JwtCookies.REFRESH_TOKEN_KEY.equals(name))
                        && !names.add(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 拦截不可信认证请求。
     * 拒绝通道混用、重复凭据和缺少防跨站标记的浏览器写入。
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        boolean nativeLogin = request.getRequestURI().equals(request.getContextPath() + "/auth/native/login");
        boolean webLogin = request.getRequestURI().equals(request.getContextPath() + "/auth/login");
        boolean bearer = request.getHeader("Authorization") != null;
        boolean browser = request.getHeader("Origin") != null || request.getHeader("Sec-Fetch-Mode") != null
                || request.getHeader("Sec-Fetch-Site") != null;

        // 拒绝缺少防护头、凭据歧义或来源异常的浏览器请求
        if (missingBrowserHeader(request) || ambiguousCookies(request) || (hasAuthCookie(request) && (nativeLogin || bearer)) || (nativeLogin && (browser || bearer))
                || (webLogin && bearer) || java.util.Collections.list(request.getHeaders("Authorization")).size() > 1) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        chain.doFilter(request, response);
    }
}
