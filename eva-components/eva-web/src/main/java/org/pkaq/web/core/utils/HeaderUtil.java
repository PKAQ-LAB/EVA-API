package org.pkaq.web.core.utils;

import jakarta.servlet.http.HttpServletRequest;

import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;


/** 原始请求头读取工具。认证身份以请求内绑定的 ThreadUser 为准，外部请求头只能作为普通输入。 */
public class HeaderUtil {
    public static String getHeader(HttpServletRequest request, String name, Charset charset) {
        String header = request.getHeader(name);
        if (header != null) {
            header = URLDecoder.decode(header, charset);
        }
        return header;
    }

    /**
     * 获取header中的 userid
     *
     * @param request
     * @return
     */
    public static String getUserId(HttpServletRequest request) {
        return getHeader(request, "userId", StandardCharsets.UTF_8);
    }

    /**
     * 获取header中的 username
     *
     * @param request
     * @return
     */
    public static String getUserName(HttpServletRequest request) {
        return getHeader(request, "userName", StandardCharsets.UTF_8);
    }

    /**
     * 获取header中的角色
     *
     * @param request
     * @return
     */
    public static String getRoles(HttpServletRequest request) {
        return getHeader(request, "authorities", StandardCharsets.UTF_8);
    }

    public static String[] getRolesArray(HttpServletRequest request) {
        String roles = getHeader(request, "authorities", StandardCharsets.UTF_8);
        return null == roles ? null : roles.split(",");
    }

}
