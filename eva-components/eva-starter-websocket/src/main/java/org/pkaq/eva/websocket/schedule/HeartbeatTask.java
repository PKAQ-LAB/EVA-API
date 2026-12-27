package org.pkaq.eva.websocket.schedule;

import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.websocket.handler.WebSocketSessionManager;
import org.pkaq.eva.websocket.service.WebSocketService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * websocket心跳检测
 *
 * @author PKAQ
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HeartbeatTask {
    // WebSocket 会话服务
    private final WebSocketService webSocketService;

    /**
     * 向在线客户端发送心跳。
     * 存在已登记会话时才发起心跳广播。
     */
    @Scheduled(cron = "0/2 * * * * *")
    public void run() {
        try {
            // 没有在线连接时无需广播心跳
            if (WebSocketSessionManager.list().size() > 0) {
                webSocketService.broadcastMsg("HeartBeat:" + System.currentTimeMillis() + "");
            }
        } catch (IOException e) {
            log.error("websocket 心跳检测异常");
        }
    }
}
