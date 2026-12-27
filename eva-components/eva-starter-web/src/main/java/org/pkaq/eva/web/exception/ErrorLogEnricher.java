package org.pkaq.eva.web.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.core.advice.ExceptionInfo;
import org.pkaq.eva.web.util.IpUtils;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 在异常事件到达持久化监听器之前，补充 IP 和请求参数
 *
 * @author PKAQ
 */
@Slf4j
@Component
public class ErrorLogEnricher {

    /**
     * 补全错误发生时的请求信息。
     * 存在当前请求时提取网络与终端上下文供故障定位。
     */
    @EventListener
    @Order(0)
    public void enrich(ExceptionInfo info) {
        try {
            var attrs = RequestContextHolder.getRequestAttributes();

            // 仅在网页请求上下文中补充错误来源信息
            if (attrs instanceof ServletRequestAttributes sra) {
                HttpServletRequest request = sra.getRequest();

                info.setIp(IpUtils.getIPAddress(request));

                String query = request.getQueryString();
                info.setParams("%s %s%s".formatted(
                        request.getMethod(),
                        request.getRequestURI(),
                        query != null ? "?" + query : ""
                ));
            }
        } catch (Exception ignored) {
            // 补充信息失败不影响日志记录
        }
    }
}
