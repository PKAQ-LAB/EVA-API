package org.pkaq.eva.log.events;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.pkaq.eva.core.advice.ExceptionInfo;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.pkaq.eva.log.base.ErrorIncident;
import org.pkaq.eva.log.base.ErrorIncidentRepository;
import org.pkaq.eva.log.tenant.TenantLogContext;
import org.pkaq.eva.log.util.ErrorFingerprint;
import org.pkaq.eva.log.util.LogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeanUtils;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 错误事件聚合入库处理器。
 *
 * @author PKAQ
 */
@Component
public class ErrorIncidentEventHandler {
    /** 错误摘要只输出已脱敏事件，不复制未过滤的请求内容。 */
    private static final Logger FILE_LOG = LoggerFactory.getLogger("eva.audit.error");
    private static final String OPEN_STATUS = "OPEN";

    // 错误事件聚合仓库，未装配时仅输出脱敏后的文件日志。
    private final @Nullable ErrorIncidentRepository errorIncidentRepository;

    /**
     * 创建错误事件处理器。
     * 由宿主按需提供持久化实现，独立使用日志组件时允许仓库为空。
     */
    public ErrorIncidentEventHandler(@Nullable ErrorIncidentRepository errorIncidentRepository) {
        this.errorIncidentRepository = errorIncidentRepository;
    }

    /**
     * 将异常元数据转为脱敏后的错误事件摘要。
     * 从异常事件提取错误详情并交给错误日志存储。
     *
     * @param info 异常元数据
     */
    @EventListener
    @Order(100)
    @Async("log_task")
    public void onExceptionEvent(ExceptionInfo info) {
        ErrorIncident incident = new ErrorIncident();
        BeanUtils.copyProperties(info, incident);
        LocalDateTime now = LocalDateTime.now();
        incident.setParams(LogSanitizer.sanitize(incident.getParams(), 4_000));
        incident.setSummary(LogSanitizer.sanitize(incident.getSummary(), 1_000));
        incident.setFingerprint(ErrorFingerprint.calculate(incident));
        incident.setFirstOccurredAt(now);
        incident.setLastOccurredAt(now);
        incident.setOccurrenceCount(1L);
        incident.setStatus(OPEN_STATUS);
        TenantLogContext.runWithTenant(incident.getTenantId(),
                () -> FILE_LOG.error("{}", JsonUtil.toJson(incident)));

        // 装配存储后继续执行原有的持久化流程。
        if (null != errorIncidentRepository) {
            this.errorIncidentRepository.save(incident);
        }
    }
}
