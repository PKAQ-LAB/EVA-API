package org.pkaq.core.cache.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.pkaq.core.cache.seq.SequenceRepository;
import org.springframework.data.redis.core.BoundValueOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.types.Expiration;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 核对缓存和流水号切换过期参数后使用的时间单位与重置条件。
 */
@ExtendWith(MockitoExtension.class)
class RedisExpirationTest {
    // 通用键值操作
    @Mock
    private RedisTemplate<Object, Object> redis;

    // 写入不同有效期的缓存
    @Mock
    private ValueOperations<Object, Object> values;

    // 已绑定缓存键的操作入口
    @Mock
    private BoundValueOperations<Object, Object> bound;

    // 流水号专用模板
    @Mock
    private StringRedisTemplate sequences;

    // 流水号递增入口
    @Mock
    private ValueOperations<String, String> counters;

    /**
     * 验证普通缓存的有效期。
     * 保留毫秒、分钟、自定义单位与已绑定键的过期结果。
     */
    @Test
    void preservesCacheTimeUnits() {
        var cache = new RedisUtil(redis);
        when(redis.opsForValue()).thenReturn(values);
        when(redis.boundValueOps("renew")).thenReturn(bound);
        when(bound.expire(Expiration.milliseconds(12_000))).thenReturn(true);

        cache.setForTimeMS("short", "a", 125);
        cache.setForTimeMIN("minutes", "b", 3);
        cache.setForTimeCustom("custom", "c", 2, TimeUnit.HOURS);

        verify(values).set("short", "a", Expiration.milliseconds(125));
        verify(values).set("minutes", "b", Expiration.seconds(180));
        verify(values).set("custom", "c", Expiration.seconds(7200));
        assertTrue(cache.expire("renew", 12, TimeUnit.SECONDS));
    }

    /**
     * 验证刷新已有键的边界时长。
     * 非正值立即过期，正值不足一毫秒时仍保留一毫秒。
     */
    @ParameterizedTest
    @CsvSource({"-1, SECONDS, 0", "-1, MILLISECONDS, 0", "0, SECONDS, 0", "100, MICROSECONDS, 1"})
    void preservesExpirationBoundaries(long time, TimeUnit unit, long expectedMillis) {
        var cache = new RedisUtil(redis);
        var expiration = Expiration.milliseconds(expectedMillis);
        when(redis.boundValueOps("short")).thenReturn(bound);
        when(bound.expire(expiration)).thenReturn(true);

        assertTrue(cache.expire("short", time, unit));
        verify(bound).expire(expiration);
    }

    /**
     * 验证日流水号的过期时机。
     * 同一租户连续取号两次，只有第一次分配时设置一天的有效期。
     */
    @Test
    void expiresFirstSequenceOnly() {
        var repository = new SequenceRepository(sequences);
        String key = "seq:9:20261226";
        when(sequences.opsForValue()).thenReturn(counters);
        when(counters.increment(key)).thenReturn(1L, 2L);

        repository.getNextSequence("9", "20261226", "D");
        repository.getNextSequence("9", "20261226", "D");

        verify(sequences).expire(key, Expiration.milliseconds(86_400_000));
    }
}
