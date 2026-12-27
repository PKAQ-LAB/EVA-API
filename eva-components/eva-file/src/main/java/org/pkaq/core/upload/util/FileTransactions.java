package org.pkaq.core.upload.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.ClassUtils;

/**
 * 根据宿主事务结果清理旧文件或撤销转正，避免数据库回滚后丢失头像。
 */
@Slf4j
public final class FileTransactions {
    // 独立文件服务可以不安装事务模块
    private static final boolean HAS_TRANSACTIONS = ClassUtils.isPresent(
            "org.springframework.transaction.support.TransactionSynchronizationManager",
            FileTransactions.class.getClassLoader());

    /**
     * 限制实例创建。
     * 文件回调通过当前线程的业务事务注册。
     */
    private FileTransactions() {
    }

    /**
     * 安排旧文件删除。
     * 事务成功后才删除，无事务时同步执行并报告失败。
     */
    public static void afterCommit(String name, Runnable deletion) {
        // 非事务宿主不需要延迟删除。
        if (!active()) {
            deletion.run();
            return;
        }
        Callback.register(name, deletion, null);
    }

    /**
     * 安排转正回滚。
     * 只有数据库明确回滚时才撤销本次新文件，提交状态不明时保留现场。
     */
    static void afterRollback(Runnable restore) {
        // 仅业务事务可能在文件转正之后回滚。
        if (active()) {
            Callback.register(null, null, restore);
        }
    }

    /**
     * 检查宿主能否接收文件回调。
     * 存在实际事务但无法注册回调时禁止提前删除。
     */
    private static boolean active() {
        // 仅在事务模块存在时读取线程事务状态。
        if (!HAS_TRANSACTIONS || !TransactionSynchronizationManager.isActualTransactionActive()) {
            return false;
        }

        // 同步回调未开启时无法保证文件与业务状态一致。
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("无法在事务结束后处理文件");
        }
        return true;
    }

    /**
     * 仅在安装事务模块且存在活动事务时加载 Spring 同步接口。
     */
    private record Callback(String name, Runnable deletion, Runnable restore) implements TransactionSynchronization {
        /**
         * 登记本次操作。
         * 旧文件删除和新文件回滚分别在对应的事务阶段生效。
         */
        private static void register(String name, Runnable deletion, Runnable restore) {
            TransactionSynchronizationManager.registerSynchronization(new Callback(name, deletion, restore));
        }

        /**
         * 清理已被替换的文件。
         * 只使用调用时固定的对象键，清理失败不改变提交结果。
         */
        @Override
        public void afterCommit() {
            // 仅执行旧文件清理。
            if (null != deletion) {
                try {
                    deletion.run();
                } catch (RuntimeException exception) {
                    log.warn("旧文件清理失败，请核对文件标识 {}", name);
                }
            }
        }

        /**
         * 处理事务结束通知。
         * 确认回滚后还原本次操作移走的临时文件。
         */
        @Override
        public void afterCompletion(int status) {
            // 成功写入的文件需要继续保留。
            if (STATUS_ROLLED_BACK == status && null != restore) {
                restore.run();
            }
        }
    }
}
