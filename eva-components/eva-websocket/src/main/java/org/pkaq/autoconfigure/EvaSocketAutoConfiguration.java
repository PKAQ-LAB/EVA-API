package org.pkaq.autoconfigure;

import org.pkaq.websocket.config.WebSocketConfig;
import org.pkaq.websocket.handler.WebSocketHandler;
import org.pkaq.websocket.schedule.HeartbeatTask;
import org.pkaq.websocket.service.WebSocketService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

/**
 * 注册长连接端点和消息投递。
 * 由 eva-websocket 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
        HeartbeatTask.class, WebSocketConfig.class, WebSocketHandler.class, WebSocketService.class
})
public class EvaSocketAutoConfiguration {
}
