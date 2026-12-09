package org.pkaq.websocket.service;

import lombok.extern.slf4j.Slf4j;
import org.pkaq.websocket.handler.WebSocketSessionManager;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;

/**
 * 消息发送工具类
 *
 * @author PKAQ
 */
@Service
@Slf4j
public class WebSocketService {
    /**
     * 发送消息
     * 按目标会话定位接收端并发送消息。
     */
    public void sendMsg(WebSocketSession session, String text) throws IOException {
        log.info("【websocket消息】 单点消息:" + text);
        session.sendMessage(new TextMessage(text));
    }

    /**
     * 广播消息
     * 将同一条消息分发给已登记的连接。
     */
    public void broadcastMsg(String text) throws IOException {
        log.info("【websocket消息】广播消息:" + text);

        // 逐个处理当前登记的 WebSocket 会话
        for (WebSocketSession session : WebSocketSessionManager.list()) {
            session.sendMessage(new TextMessage(text));
        }
    }

    /**
     * 此为单点消息(多人)
     * 按目标会话定位接收端并发送消息。
     */
    public void sendMsg(String[] userIds, String message) {
        // 按目标用户编号查找消息接收端
        for (String userId : userIds) {
            WebSocketSession session = WebSocketSessionManager.get(userId);

            // 只向存在且保持打开的连接发送消息
            if (session != null && session.isOpen()) {
                try {
                    log.info("【websocket消息】 单点消息:" + message);
                    session.sendMessage(new TextMessage(message));
                } catch (Exception e) {
                    log.error("【websocket消息发送错误】:" + e.getMessage());
                }
            }
        }
    }
}