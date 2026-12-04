package org.pkaq.core.auth.config;

import org.pkaq.core.auth.util.JwtCookies;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.pkaq.web.core.utils.CookieUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/** 浏览器自定义头配合精确 CORS 白名单，拒绝跨站表单发起的写操作和混用凭据。 */
final class BrowserRequestGuard extends OncePerRequestFilter {
    private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    static boolean missingBrowserHeader(HttpServletRequest request) {
        if (SAFE.contains(request.getMethod())) {
            return false;
        }
        boolean browserLogin = request.getRequestURI().equals(request.getContextPath() + "/auth/login");
        return (browserLogin || hasAuthCookie(request)) && !"1".equals(request.getHeader("X-EVA-Request"));
    }

    private static boolean hasAuthCookie(HttpServletRequest request) {
        return CookieUtils.getCookie(request, JwtCookies.ACCESS_TOKEN_KEY) != null
                || CookieUtils.getCookie(request, JwtCookies.REFRESH_TOKEN_KEY) != null;
    }

    private static boolean ambiguousCookies(HttpServletRequest request) {
        var names = new java.util.HashSet<String>();
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                String name = cookie.getName();
                if ((JwtCookies.ACCESS_TOKEN_KEY.equals(name) || JwtCookies.REFRESH_TOKEN_KEY.equals(name))
                        && !names.add(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        boolean nativeLogin = request.getRequestURI().equals(request.getContextPath() + "/auth/native/login");
        boolean webLogin = request.getRequestURI().equals(request.getContextPath() + "/auth/login");
        boolean bearer = request.getHeader("Authorization") != null;
        boolean browser = request.getHeader("Origin") != null || request.getHeader("Sec-Fetch-Mode") != null
                || request.getHeader("Sec-Fetch-Site") != null;
        if (missingBrowserHeader(request) || ambiguousCookies(request) || (hasAuthCookie(request) && (nativeLogin || bearer)) || (nativeLogin && (browser || bearer))
                || (webLogin && bearer) || java.util.Collections.list(request.getHeaders("Authorization")).size() > 1) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        chain.doFilter(request, response);
    }
}
