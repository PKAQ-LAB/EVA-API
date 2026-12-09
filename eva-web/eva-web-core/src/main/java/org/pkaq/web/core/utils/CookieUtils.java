package org.pkaq.web.core.utils;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.Objects;

/**
 * 统一处理浏览器 Cookie 的写入、读取与清理。
 */
public class CookieUtils {

    /**
     * 添加或更新 Cookie
     * 按指定路径、期限与安全属性写入响应。
     *
     * @param response 响应对象
     * @param name     Cookie 名称
     * @param value    Cookie 值（传 null 表示删除）
     * @param maxAge   存活时间（秒），0 表示删除，负数表示会话级 Cookie
     * @param path     Cookie 作用路径（推荐为 "/"）
     * @param domain   Cookie 作用域（如 "example.com"，可为 null）
     */
    public static void addCookie(HttpServletResponse response,
                                 String name,
                                 String value,
                                 int maxAge,
                                 String path,
                                 String domain) {
        addCookie(response, name, value, maxAge, path, domain, false, "Lax");
    }

    /**
     * 添加或更新带安全策略的 Cookie。
     * 按指定路径、期限与安全属性写入响应。
     *
     * @param response 响应对象
     * @param name Cookie 名称
     * @param value Cookie 值
     * @param maxAge 存活时间
     * @param path 作用路径
     * @param domain 作用域
     * @param secure 是否仅允许 HTTPS 传输
     * @param sameSite 跨站策略
     */
    public static void addCookie(HttpServletResponse response,
                                 String name,
                                 String value,
                                 int maxAge,
                                 String path,
                                 String domain,
                                 boolean secure,
                                 String sameSite) {
        Objects.requireNonNull(response, "HttpServletResponse must not be null");
        Objects.requireNonNull(name, "Cookie name must not be null");

        Cookie cookie = new Cookie(name, value);

        // 设置有效期
        cookie.setMaxAge(maxAge);

        // 规范化路径（推荐 "/"）
        if (path == null || path.isBlank()) {
            cookie.setPath("/");
        } else {
            cookie.setPath(path);
        }

        // 仅当域名不为空时才设置，否则可能导致跨域写入失败
        if (domain != null && !domain.isBlank()) {
            cookie.setDomain(domain);
        }

        // 安全策略：HttpOnly 默认启用
        cookie.setHttpOnly(true);

        cookie.setSecure(secure);
        cookie.setAttribute("SameSite", normalizeSameSite(sameSite));

        response.addCookie(cookie);
    }

    /**
     * 删除 Cookie（封装版）
     * 匹配原有发送范围并将有效期归零。
     */
    public static void clearCookie(HttpServletResponse response,
                                   String name,
                                   String path,
                                   String domain) {
        addCookie(response, name, null, 0, path, domain);
    }

    /**
     * 按指定安全策略删除 Cookie。
     * 匹配原有发送范围并将有效期归零。
     */
    public static void clearCookie(HttpServletResponse response,
                                   String name,
                                   String path,
                                   String domain,
                                   boolean secure,
                                   String sameSite) {
        addCookie(response, name, null, 0, path, domain, secure, sameSite);
    }

    /**
     * 从cookie中获取值
     * 按名称匹配客户端发送的条目。
     */
    public static String getCookie(HttpServletRequest request, String name) {
        // 请求带有浏览器凭据时才查找目标值
        if (request.getCookies() != null) {
            // 依次查找名称符合要求的浏览器凭据
            for (Cookie cookie : request.getCookies()) {
                // 按名称精确取回指定的浏览器凭据
                if (cookie.getName().equals(name)) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }

    /**
     * 规范跨站发送策略。
     * 将配置值转换为响应可用的 SameSite 属性。
     */
    private static String normalizeSameSite(String sameSite) {
        // 未指定跨站策略时默认采用宽松限制
        if (sameSite == null || sameSite.isBlank()) {
            return "Lax";
        }

        // 将严格跨站策略规范为标准写法
        if ("Strict".equalsIgnoreCase(sameSite)) {
            return "Strict";
        }

        // 将允许跨站的策略规范为标准写法
        if ("None".equalsIgnoreCase(sameSite)) {
            return "None";
        }
        return "Lax";
    }
}
