package org.pkaq.web.core.utils;

import jakarta.servlet.http.HttpServletRequest;

import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;


/**
 * 原始请求头读取工具。认证身份以请求内绑定的 CurrentUser 为准，外部请求头只能作为普通输入。
 */
public class HeaderUtil {
    /**
     * 读取请求头文本。
     * 按指定字符集解码请求头值。
     */
    public static String getHeader(HttpServletRequest request, String name, Charset charset) {
        String header = request.getHeader(name);

        // 请求头存在时还原其中的地址编码
        if (header != null) {
            header = URLDecoder.decode(header, charset);
        }
        return header;
    }

    /**
     * 获取header中的 userid
     * 按约定字符集读取用户标识头。
     *
     * @param request
     * @return
     */
    public static String getUserId(HttpServletRequest request) {
        return getHeader(request, "userId", StandardCharsets.UTF_8);
    }

    /**
     * 获取header中的 username
     * 解码用户名称头以保留非英文字符。
     *
     * @param request
     * @return
     */
    public static String getUserName(HttpServletRequest request) {
        return getHeader(request, "userName", StandardCharsets.UTF_8);
    }

    /**
     * 获取header中的角色
     * 提取权限头中的角色文本。
     *
     * @param request
     * @return
     */
    public static String getRoles(HttpServletRequest request) {
        return getHeader(request, "authorities", StandardCharsets.UTF_8);
    }

    /**
     * 拆分角色标识。
     * 将权限头的角色列表转换为数组。
     */
    public static String[] getRolesArray(HttpServletRequest request) {
        String roles = getHeader(request, "authorities", StandardCharsets.UTF_8);
        return null == roles ? null : roles.split(",");
    }

}
