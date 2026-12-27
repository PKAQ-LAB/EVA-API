package org.pkaq.eva.web.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.core.codes.BizCode;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.support.RequestContextUtils;

/**
 * 统一响应工具类
 */
@Slf4j
public class ResponseUtil {
    /**
     * 写入认证流程返回的业务响应。
     * 默认沿用成功的 HTTP 状态，业务结果由响应体表示。
     */
    public static void write(HttpServletRequest request, HttpServletResponse response,
                             Response<?> body) throws IOException {
        write(request, response, HttpStatus.OK, body);
    }

    /**
     * 在 MVC 之外解析认证消息。
     * 使用当前请求的应用消息源和语言，未装配容器时保留响应原文。
     */
    public static void write(HttpServletRequest request, HttpServletResponse response,
                             HttpStatus status, Response<?> body) throws IOException {
        var context = RequestContextUtils.findWebApplicationContext(request);

        // 仅处理携带业务枚举的消息，保留自定义文案及原响应中的权限字段。
        if (context != null && body.getMtype() instanceof BizCode biz) {
            body.setMessage(I18NHelper.resolve(context, biz, RequestContextUtils.getLocale(request), body.getArgs()));
        }
        write(response, status, body);
    }

    /**
     * 直接输出接口响应。
     * 检查响应是否已提交，再按指定状态写入统一结果。
     */
    public static void write(HttpServletResponse response,
                             Response<?> body) throws IOException {
        write(response, HttpStatus.OK, body);
    }

    /**
     * 直接输出接口响应。
     * 检查响应是否已提交，再按指定状态写入统一结果。
     */
    public static void write(HttpServletResponse response,
                             HttpStatus status,
                             Response<?> body) throws IOException {

        // 响应已经提交时避免二次写入
        if (response.isCommitted()) {
            log.warn("响应已提交，无法再次写入");
            return;
        }

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8);

        String json = JsonUtil.toJson(body);
        response.getWriter().write(json);
        response.getWriter().flush();
    }
}
