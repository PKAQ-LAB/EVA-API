package org.pkaq.web.core.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 缓存请求体过滤器
 *
 * @author PKAQ
 * @date 2026-03-17
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class CachedBodyFilter extends OncePerRequestFilter {

    /**
     * 提供可重复读取的请求。
     * 在下游处理前缓存原始请求体，便于校验和业务解析共用。
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String method = request.getMethod();
        String path = request.getRequestURI();

        // 对可能携带正文的请求安装可重复读取的包装器
        if ("POST".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method)) {

            log.trace("包装请求以支持 Body 重复读取 - method: {}, path: {}", method, path);

            try {
                CachedBodyHttpServletRequest wrappedRequest = new CachedBodyHttpServletRequest(request);
                filterChain.doFilter(wrappedRequest, response);
            } catch (IOException e) {
                log.error("缓存请求体失败 - path: {}", path, e);
                filterChain.doFilter(request, response);
            }
        } else {
            filterChain.doFilter(request, response);
        }
    }

    /**
     * 判定请求是否需要缓存。
     * 跳过不适用请求体缓存的访问场景。
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();

        return path.startsWith("/static/")
                || path.startsWith("/public/")
                || path.startsWith("/actuator/health")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs")
                || path.equals("/favicon.ico");
    }
}
