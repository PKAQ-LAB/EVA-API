package org.pkaq.core.upload.rustfs;

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 在宿主开启 Spring 事务时延迟清理旧文件，避免头像更新回滚后丢失原图。
 */
@Slf4j
final class RustFsDeletion {
    /**
     * 限制实例创建。
     * 仅从支持事务的宿主进入清理注册流程。
     */
    private RustFsDeletion() {
    }

    /**
     * 按事务状态安排对象删除。
     * 事务提交后才清理旧图，无事务时直接处理。
     */
    static void afterCommit(String name, Runnable deletion) {
        // 文件服务独立运行或未进入事务时保持同步删除语义。
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            deletion.run();
            return;
        }

        // 事务存在但不能注册回调时禁止提前删除。
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("无法在事务提交后清理文件");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 在事务提交成功后删除旧对象。
             * 复用请求期间已校验的对象键，不再读取线程身份。
             */
            @Override
            public void afterCommit() {
                try {
                    deletion.run();
                } catch (RuntimeException exception) {
                    // 数据库已提交，保留清理线索，避免误报业务失败或记录请求头。
                    log.warn("RustFS 旧文件清理失败，请核对文件标识 {}", name);
                }
            }
        });
    }
}
