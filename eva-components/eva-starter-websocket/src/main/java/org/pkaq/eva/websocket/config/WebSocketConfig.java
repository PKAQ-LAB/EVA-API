package org.pkaq.eva.websocket.config;

import lombok.RequiredArgsConstructor;
import org.pkaq.eva.websocket.handler.UserHandshakeInterceptor;
import org.pkaq.eva.websocket.handler.WebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.ClassUtils;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 注册 WebSocket 端点和消息处理入口。
 * @author PKAQ
 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    // WebSocket 消息处理器
    private final WebSocketHandler webSocketHandler;

    /**
     * 注册长连接入口。
     * 保留同源校验，仅在宿主提供身份上下文时绑定推送接收人。
     */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        var endpoint = registry.addHandler(webSocketHandler, "/websocket");

        // 独立 WebSocket 宿主可仅通过连接编号发送。
        if (ClassUtils.isPresent("org.pkaq.eva.access.context.UserContext", getClass().getClassLoader())) {
            endpoint.addInterceptors(new UserHandshakeInterceptor());
        }
    }
}
