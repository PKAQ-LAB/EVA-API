package org.pkaq.sys.version;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端缓存失效标记，只做刷新提示，不能替代后端权限检查。
 *
 * @author PKAQ
 * @date 2026-12-09
 */
@Slf4j
@Component
public class ClientVersionStore {
    private final HashOperations<String, String, String> hash;
    private final String key;
    private final Set<String> pending = ConcurrentHashMap.newKeySet();

    /** 按部署环境区分版本空间，保留共享字段与租户字段供一次 HMGET 读取。 */
    public ClientVersionStore(StringRedisTemplate redis,
                              @Value("${spring.application.name:eva}") String application,
                              @Value("${spring.profiles.active:default}") String profile) {
        hash = redis.opsForHash();
        key = "eva:client-version:" + application + ":" + profile;
    }

    /** 同一个事务内，同一范围同一类变更只发布一次。 */
    @EventListener
    public void onChange(ClientVersionChanges change) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            increment(change.field());
            return;
        }
        for (var callback : TransactionSynchronizationManager.getSynchronizations()) {
            if (callback instanceof Update update && update.field.equals(change.field())) {
                return;
            }
        }
        TransactionSynchronizationManager.registerSynchronization(new Update(change.field()));
    }

    /** 读取共享和私有计数之和，任一侧变化都会改变对应的版本。 */
    public String getVersion(long tenantId) {
        try {
            List<String> fields = List.of("epoch", "global:dict", "global:menu", "global:perm",
                    tenantId + ":dict", tenantId + ":menu", tenantId + ":perm");
            List<String> values = hash.multiGet(key, fields);
            // 先确认缓存可读，只补发本次请求相关的通知，避免故障时逐个重试所有租户。
            boolean retried = false;
            if (!pending.isEmpty()) {
                for (String field : fields) {
                    if (pending.remove(field)) {
                        increment(field);
                        retried = true;
                    }
                }
            }
            if (null == values.getFirst()) {
                // 整个版本键被清理后建立新基数，避免从零计数时与客户端已有快照重合。
                hash.putIfAbsent(key, "epoch", String.valueOf(System.currentTimeMillis() * 1000L));
                retried = true;
            }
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

    private long version(long epoch, List<String> values, int index) {
        String shared = values.get(index);
        String local = values.get(index + 3);
        long base = Math.addExact(epoch, null == shared ? 0L : Long.parseLong(shared));
        return Math.addExact(base, null == local ? 0L : Long.parseLong(local));
    }

    private void increment(String field) {
        try {
            hash.increment(key, field, 1L);
        } catch (DataAccessException exception) {
            pending.add(field);
            log.warn("业务已提交，客户端版本更新等待重试", exception);
        }
    }

    /** 事务回滚时不改变客户端版本。 */
    private final class Update implements TransactionSynchronization {
        private final String field;

        private Update(String field) {
            this.field = field;
        }

        @Override
        public void afterCompletion(int status) {
            if (STATUS_COMMITTED == status) {
                increment(field);
            }
        }
    }
}
