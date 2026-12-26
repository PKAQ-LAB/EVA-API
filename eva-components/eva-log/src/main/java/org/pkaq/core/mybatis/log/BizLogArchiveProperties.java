package org.pkaq.core.mybatis.log;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 绑定业务日志冷热归档策略，关闭新日志采集后仍可单独归档历史记录。
 */
@Data
@Component
@ConfigurationProperties(prefix = BizLogArchiveProperties.PREFIX)
public class BizLogArchiveProperties {
    // 归档配置与任务装配条件共用此前缀
    static final String PREFIX = "eva.bizlog.archive";

    // 默认每天凌晨两点二十分执行
    static final String DEFAULT_CRON = "0 20 2 * * *";

    // 默认按上海时区调度
    static final String DEFAULT_ZONE = "Asia/Shanghai";

    // 是否启用自动归档
    private boolean enabled = true;

    // 热数据保留月数
    private int afterMonths = 6;

    // 单批归档条数
    private int batchSize = 1000;

    // 单次任务最大批次数
    private int maxBatches = 100;

    // 归档任务表达式
    private String cron = DEFAULT_CRON;

    // 归档任务时区
    private String zone = DEFAULT_ZONE;
}
