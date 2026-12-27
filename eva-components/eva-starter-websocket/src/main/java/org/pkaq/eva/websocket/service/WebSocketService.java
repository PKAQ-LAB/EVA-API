package org.pkaq.eva.websocket.service;

import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.websocket.handler.WebSocketSessionManager;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/**
 * 消息发送工具类
 *
 * @author PKAQ
 */
@Service
@Slf4j
public class WebSocketService {
    /**
     * 向指定连接发送消息。
     * 同一连接的业务消息与心跳按顺序写入。
     */
    public void sendMsg(WebSocketSession session, String text) throws IOException {
        synchronized (session) {
            session.sendMessage(new TextMessage(text));
        }
    }

    /**
     * 向所有已连接的客户端广播。
     * 仅适用于心跳等允许所有连接接收的内容。
     */
    public void broadcastMsg(String text) throws IOException {
        // 单个连接失败不影响其余连接。
        for (WebSocketSession session : WebSocketSessionManager.list()) {
            sendIfOpen(session, text);
        }
    }

    /**
     * 按连接编号发送。
     * 保持已有调用按握手产生的连接编号查找的行为。
     */
    public void sendMsg(String[] connectionIds, String message) {
        // 只向明确指定的连接发送。
        for (String connectionId : connectionIds) {
            sendIfOpen(WebSocketSessionManager.get(connectionId), message);
        }
    }

    /**
     * 按租户和用户发送。
     * 遍历当前节点同一身份的全部连接，不回退到连接编号或用户名。
     */
    public void sendToUser(long tenantId, long userId, String message) {
        // 未确认身份和其他租户的连接均不投递。
        for (WebSocketSession session : WebSocketSessionManager.list()) {
            // 两个编号都来自握手时的服务端身份。
            if (WebSocketSessionManager.belongsTo(session, tenantId, userId)) {
                sendIfOpen(session, message);
            }
        }
    }

    /**
     * 尝试向单个在线连接投递。
     * 关闭或发送失败时跳过本次投递，不记录消息正文。
     */
    private void sendIfOpen(WebSocketSession session, String message) {
        // 连接可能在遍历期间断开。
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            sendMsg(session, message);
        } catch (IOException | IllegalStateException exception) {
            log.warn("消息发送失败，连接编号 {}", session.getId(), exception);
        }
    }
}
