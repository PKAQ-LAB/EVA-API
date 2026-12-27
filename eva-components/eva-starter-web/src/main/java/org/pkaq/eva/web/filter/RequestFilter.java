package org.pkaq.eva.web.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.web.properties.Cloud;
import org.pkaq.eva.web.properties.EvaWebProperties;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 请求拦截，避免服务绕过接口被直接访问
 *
 * @author PKAQ
 */
@Slf4j
@Component
public class RequestFilter extends OncePerRequestFilter {
    // EVA 应用配置
    private final EvaWebProperties webProperties;

    /**
     * 初始化请求入口策略。
     * 保存当前应用的网关与访问配置。
     */
    public RequestFilter(EvaWebProperties webProperties) {
        this.webProperties = webProperties;
    }

    /**
     * 核验进入应用的请求。
     * 区分跨域预检与业务请求，按网关配置执行入口检查。
     */
    @Override
    public void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws IOException, ServletException {
        Cloud cloud = this.webProperties.getCloud();
        boolean corsPreflight = HttpMethod.OPTIONS.matches(request.getMethod());

        // 云端模式拒绝缺少网关标记的非预检请求
        if (!corsPreflight && cloud.isEnable()
                && !cloud.getRequestValue().equals(request.getHeader(cloud.getRequestHeader()))) {
            log.warn("拒绝未经过网关转发的请求: method={}, uri={}", request.getMethod(), request.getRequestURI());
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        filterChain.doFilter(request, response);
    }

    /**
     * 跳过错误转发。
     * 防止同一失败请求重复执行入口校验。
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return true;
    }
}
