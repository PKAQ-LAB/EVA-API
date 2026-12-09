package org.pkaq.websocket.config;

import lombok.RequiredArgsConstructor;
import org.pkaq.websocket.handler.WebSocketHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServerEndpointExporter;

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
     * 服务端端点导出器。
     * 使用当前配置创建 ServerEndpointExporter 实例。
     */
    @Bean
    public ServerEndpointExporter serverEndpointExporter() {
        return new ServerEndpointExporter();
    }

    /**
     * 注册网页连接处理器。
     * 将消息处理器与对应的连接路径关联。
     */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry
                .addHandler(webSocketHandler, "/websocket")
                //允许跨域，方便本地调试，生产建议去掉
                .setAllowedOrigins("*");
        //.setAllowedOriginPatterns("*")
        //.withSockJS();
    }
}