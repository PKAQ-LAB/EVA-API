package org.pkaq.web.core.utils;

import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.util.json.JsonUtil;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 统一响应工具类
 */
@Slf4j
public class ResponseUtil {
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
