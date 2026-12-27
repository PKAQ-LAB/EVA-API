package org.pkaq.eva.log.events;

import org.jspecify.annotations.Nullable;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.pkaq.eva.log.base.BizLogEntity;
import org.pkaq.eva.log.base.BusinessLogRepository;
import org.pkaq.eva.log.tenant.TenantLogContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 业务日志事件处理器。
 *
 * @author PKAQ
 */
@Component
public class BusinessLogEventHandler {
    /** 脱敏后的业务事件专用文件输出。 */
    private static final Logger FILE_LOG = LoggerFactory.getLogger("eva.audit.operation");
    public static final String FAILURE_PREFIX = "【操作失败】";

    // 业务日志读写仓库，未装配时仅输出脱敏后的文件日志。
    private final @Nullable BusinessLogRepository businessLogRepository;

    /**
     * 创建业务日志处理器。
     * 由宿主按需提供持久化实现，独立使用日志组件时允许仓库为空。
     */
    public BusinessLogEventHandler(@Nullable BusinessLogRepository businessLogRepository) {
        this.businessLogRepository = businessLogRepository;
    }

    /**
     * 事务提交后异步保存业务日志。
     * 事务成功后记录本次已生效的业务操作。
     *
     * @param event 业务日志事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Async("log_task")
    public void listenerCommit(BizLogEvent event) {
        BizLogEntity entity = (BizLogEntity) event.getSource();
        TenantLogContext.runWithTenant(entity.getTenantId(), () -> FILE_LOG.info("{}", JsonUtil.toJson(entity)));

        // 装配存储后继续执行原有的持久化流程。
        if (null != businessLogRepository) {
            this.businessLogRepository.save(entity);
        }
    }

    /**
     * 事务回滚后为业务日志标记失败并异步保存。
     * 在事务回滚后记录本次未完成的操作。
     *
     * @param event 业务日志事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
    @Async("log_task")
    public void listenerRollback(BizLogEvent event) {
        BizLogEntity logEntity = (BizLogEntity) event.getSource();

        // 缺少业务日志实体时结束事件处理
        if (logEntity == null) {
            return;
        }
        logEntity.setSuccess(Boolean.FALSE);

        // 已记录业务拒绝或异常时，回滚不重复添加失败标识。
        if (!String.valueOf(logEntity.getDescription()).startsWith(FAILURE_PREFIX)) {
            logEntity.setDescription(FAILURE_PREFIX + logEntity.getDescription());
        }
        TenantLogContext.runWithTenant(logEntity.getTenantId(),
                () -> FILE_LOG.info("{}", JsonUtil.toJson(logEntity)));

        // 装配存储后继续执行原有的持久化流程。
        if (null != businessLogRepository) {
            this.businessLogRepository.save(logEntity);
        }
    }
}
