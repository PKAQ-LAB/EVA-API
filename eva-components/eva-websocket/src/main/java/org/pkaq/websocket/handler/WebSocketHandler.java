package org.pkaq.websocket.handler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import java.nio.ByteBuffer;

/**
 * 维护连接生命周期并接收客户端消息。
 * @author PKAQ
 */
@Component
@Slf4j
public class WebSocketHandler extends AbstractWebSocketHandler {

    /**
     * socket连接成功后触发
     * 连接建立后将当前会话纳入连接管理。
     *
     * @param session
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        // 获取当前用户
        String key = session.getId();
        log.info("【有新的客户端连接了】：{}", key);
        WebSocketSessionManager.add(key, session);
        log.info("【websocket消息】有新的连接，总数为:" + WebSocketSessionManager.SESSION_POOL.size());
    }

    /**
     * 获得客户端传来的消息
     * 读取会话传来的文本负载并记录接收信息。
     *
     * @param session
     * @param message
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        // 客户端发送普通文件信息时触发
        String payload = message.getPayload();
        log.info("【websocket消息】收到客户端消息:" + payload);
    }

    /**
     * 客户端发送二进信息是触发
     * 读取消息缓冲区并记录收到的负载信息。
     *
     * @param session
     * @param message
     */
    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        ByteBuffer payload = message.getPayload();
        log.info("发送二进制消息:" + payload.toString());
    }

    /**
     * 异常时触发
     * 记录异常并移除、关闭失效的会话。
     *
     * @param session
     * @param exception
     */
    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        // 获取当前用户
        String key = session.getId();

        log.error("用户错误,原因:" + exception.getMessage());
        WebSocketSessionManager.removeAndClose(key);
    }

    /**
     * socket连接关闭后触发
     * 连接关闭后清理对应的会话登记。
     *
     * @param session
     * @param status
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {

        // 获取当前用户
        String key = session.getId();
        WebSocketSessionManager.removeAndClose(key);
        log.info("【websocket消息】连接断开，总数为:" + WebSocketSessionManager.SESSION_POOL.size());
    }
}