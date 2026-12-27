package org.pkaq.eva.websocket.autoconfigure;

import org.pkaq.eva.websocket.config.WebSocketConfig;
import org.pkaq.eva.websocket.handler.WebSocketHandler;
import org.pkaq.eva.websocket.schedule.HeartbeatTask;
import org.pkaq.eva.websocket.service.WebSocketService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

/**
 * 注册长连接端点和消息投递。
 * 由 eva-starter-websocket 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
        HeartbeatTask.class, WebSocketConfig.class, WebSocketHandler.class, WebSocketService.class
})
public class EvaSocketAutoConfiguration {
}
