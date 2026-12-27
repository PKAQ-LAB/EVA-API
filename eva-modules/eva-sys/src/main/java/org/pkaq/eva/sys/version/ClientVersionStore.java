package org.pkaq.eva.sys.version;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 客户端缓存失效标记，只做刷新提示，不能替代后端权限检查。
 *
 * @author PKAQ
 * @date 2026-12-09
 */
@Slf4j
@Component
public class ClientVersionStore {
    // Redis 版本计数哈希表操作接口
    private final HashOperations<String, String, String> hash;

    // 客户端版本计数在 Redis 中的存储键
    private final String key;

    // 当前事务提交后需要更新的版本计数项
    private final Set<String> pending = ConcurrentHashMap.newKeySet();

    /**
     * 按部署环境区分版本空间，保留共享字段与租户字段供一次 HMGET 读取。
     * 按应用与运行环境隔离 Redis 中的版本计数。
     */
    public ClientVersionStore(StringRedisTemplate redis,
                              @Value("${spring.application.name:eva}") String application,
                              @Value("${spring.profiles.active:default}") String profile) {
        hash = redis.opsForHash();
        key = "eva:client-version:" + application + ":" + profile;
    }

    /**
     * 同一个事务内，同一范围同一类变更只发布一次。
     * 事务内合并同类变更并等待提交，无同步事务时直接更新。
     */
    @EventListener
    public void onChange(ClientVersionChanges change) {
        // 没有事务同步时立即递增受影响的版本
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            increment(change.field());
            return;
        }

        // 检查同一事务已登记的版本更新任务
        for (var callback : TransactionSynchronizationManager.getSynchronizations()) {
            // 同一事务内相同版本只需递增一次
            if (callback instanceof Update update && update.field.equals(change.field())) {
                return;
            }
        }
        TransactionSynchronizationManager.registerSynchronization(new Update(change.field()));
    }

    /**
     * 读取共享和私有计数之和，任一侧变化都会改变对应的版本。
     * 一次取得基线、全局及本租户计数，分别计算字典、菜单和权限版本。
     */
    public String getVersion(long tenantId) {
        try {
            List<String> fields = List.of("epoch", "global:dict", "global:menu", "global:perm",
                    tenantId + ":dict", tenantId + ":menu", tenantId + ":perm");
            List<String> values = hash.multiGet(key, fields);
            // 先确认缓存可读，只补发本次请求相关的通知，避免故障时逐个重试所有租户。
            boolean retried = false;

            // 存在待补偿的更新时核对本次所需版本
            if (!pending.isEmpty()) {
                // 逐个核查当前客户端关心的版本字段
                for (String field : fields) {
                    // 对命中本次读取范围的失败项补做版本递增
                    if (pending.remove(field)) {
                        increment(field);
                        retried = true;
                    }
                }
            }

            // 版本基准缺失时以原子方式初始化
            if (null == values.getFirst()) {
                // 整个版本键被清理后建立新基数，避免从零计数时与客户端已有快照重合。
                hash.putIfAbsent(key, "epoch", String.valueOf(System.currentTimeMillis() * 1000L));
                retried = true;
            }

            // 完成补偿后重新读取最新版本集合
            if (retried) {
                values = hash.multiGet(key, fields);
            }
            long epoch = Long.parseLong(values.getFirst());
            return version(epoch, values, 1) + "." + version(epoch, values, 2) + "." + version(epoch, values, 3);
        } catch (DataAccessException | NumberFormatException | ArithmeticException exception) {
            log.warn("客户端版本读取失败，本次响应省略版本头", exception);
            return null;
        }
    }

    /**
     * 合成一项有效版本。
     * 对起始值、共享增量和租户增量进行带溢出检查的累加。
     */
    private long version(long epoch, List<String> values, int index) {
        String shared = values.get(index);
        String local = values.get(index + 3);
        long base = Math.addExact(epoch, null == shared ? 0L : Long.parseLong(shared));
        return Math.addExact(base, null == local ? 0L : Long.parseLong(local));
    }

    /**
     * 递增指定业务计数。
     * 使用 Redis 原子增加版本，存储异常时保留待处理项。
     */
    private void increment(String field) {
        try {
            hash.increment(key, field, 1L);
        } catch (DataAccessException exception) {
            pending.add(field);
            log.warn("业务已提交，客户端版本更新等待重试", exception);
        }
    }

    /**
     * 事务回滚时不改变客户端版本。
     */
    private final class Update implements TransactionSynchronization {
        // 客户端版本计数项
        private final String field;

        /**
         * 登记待更新的版本项。
         * 记录本次事务涉及的计数字段。
         */
        private Update(String field) {
            this.field = field;
        }

        /**
         * 在事务结束后刷新版本。
         * 仅对成功提交的业务变更递增计数，回滚不触发同步。
         */
        @Override
        public void afterCompletion(int status) {
            // 仅在业务事务提交成功后更新客户端版本
            if (STATUS_COMMITTED == status) {
                increment(field);
            }
        }
    }
}
