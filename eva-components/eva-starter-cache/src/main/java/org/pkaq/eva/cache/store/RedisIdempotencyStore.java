package org.pkaq.eva.cache.store;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.idempotency.IIdempotencyStore;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis 幂等状态存储。
 *
 * @author PKAQ
 * @date 2026-10-09
 */
@Component
@RequiredArgsConstructor
public class RedisIdempotencyStore implements IIdempotencyStore {

    private static final String KEY_PREFIX = "eva:idempotency:";

    // Redis 数据访问模板
    private final RedisTemplate<Object, Object> redisTemplate;

    /**
     * 在指定时间内首次占用幂等键。
     * 以限时占用结果判断同一业务键是否允许继续提交。
     *
     * @param key 业务幂等键
     * @param ttl 锁定时间
     * @return 是否成功占用
     */
    @Override
    public boolean acquire(String key, Duration ttl) {
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(KEY_PREFIX + key, Boolean.TRUE, ttl);
        return Boolean.TRUE.equals(acquired);
    }
}
