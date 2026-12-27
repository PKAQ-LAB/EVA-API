package org.pkaq.autoconfigure;

import org.pkaq.core.log.config.BizLogProperties;
import org.pkaq.core.log.config.LogAsyncConfig;
import org.pkaq.core.log.events.BusinessLogEventHandler;
import org.pkaq.core.log.events.ErrorIncidentEventHandler;
import org.pkaq.core.log.pointcut.BizLogAdvice;
import org.pkaq.core.mybatis.exception.PostgresErrorIncidentRepository;
import org.pkaq.core.mybatis.log.BizLogArchiveJob;
import org.pkaq.core.mybatis.log.BizLogArchiveProperties;
import org.pkaq.core.mybatis.log.PostgresBusinessLogRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * 注册业务日志、异常记录和归档。
 * 由 eva-log 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@Import({
        BizLogAdvice.class, BizLogArchiveJob.class, BizLogArchiveProperties.class, BizLogProperties.class,
        BusinessLogEventHandler.class, ErrorIncidentEventHandler.class, LogAsyncConfig.class,
        PostgresBusinessLogRepository.class, PostgresErrorIncidentRepository.class
})
public class EvaLogAutoConfiguration {
}
