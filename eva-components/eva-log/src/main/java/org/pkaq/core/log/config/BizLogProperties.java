package org.pkaq.core.log.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 绑定业务日志采集开关，独立于日志存储和历史归档。
 */
@Data
@Component
@ConfigurationProperties(prefix = BizLogProperties.PREFIX)
public class BizLogProperties {
    // 采集配置与日志切面的装配条件共用此前缀
    public static final String PREFIX = "eva.bizlog";

    // 默认关闭业务日志采集
    private boolean enabled;
}
