package org.pkaq.eva.web.properties;

import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 绑定 Web 请求入口的网关、可信代理及重复提交策略。
 */
@Data
@Component
@ConfigurationProperties(prefix = "eva")
public class EvaWebProperties {
    // 微服务访问配置
    private Cloud cloud = new Cloud();

    // 客户端信息采集配置
    private ClientInfoProperties clientInfo = new ClientInfoProperties();

    // 是否启用重复提交判断
    private boolean norepeatCheck;

    // 重复提交锁定时间
    private Duration norepeatTtl = Duration.ofSeconds(1);

    /**
     * 读取云。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public Cloud getCloud() {
        return null == cloud ? new Cloud() : cloud;
    }

    /**
     * 读取客户端信息。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public ClientInfoProperties getClientInfo() {
        return null == clientInfo ? new ClientInfoProperties() : clientInfo;
    }
}
