package org.pkaq.eva.log.autoconfigure;

import org.pkaq.eva.log.BizLogArchiveJob;
import org.pkaq.eva.log.BizLogArchiveProperties;
import org.pkaq.eva.log.PostgresBusinessLogRepository;
import org.pkaq.eva.log.config.BizLogProperties;
import org.pkaq.eva.log.config.LogAsyncConfig;
import org.pkaq.eva.log.events.BusinessLogEventHandler;
import org.pkaq.eva.log.events.ErrorIncidentEventHandler;
import org.pkaq.eva.log.exception.PostgresErrorIncidentRepository;
import org.pkaq.eva.log.pointcut.BizLogAdvice;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * 注册业务日志、异常记录和归档。
 * 由 eva-starter-log 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@Import({
        BizLogAdvice.class, BizLogArchiveJob.class, BizLogArchiveProperties.class, BizLogProperties.class,
        BusinessLogEventHandler.class, ErrorIncidentEventHandler.class, LogAsyncConfig.class,
        PostgresBusinessLogRepository.class, PostgresErrorIncidentRepository.class
})
public class EvaLogAutoConfiguration {
}
