package org.pkaq.eva.cache.util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.types.Expiration;
import org.springframework.stereotype.Component;

/**
 * 读取 EVA 字符串缓存，维护有效期并按业务前缀扫描缓存条目。
 */
@Component
@RequiredArgsConstructor
public class RedisUtil {
    // 复用宿主配置的键值序列化规则
    private final RedisTemplate<Object, Object> redisTemplate;

    /**
     * 获取字符串缓存。
     * 保持令牌等业务值的原始字符串，键不存在时返回空值。
     */
    public String get(String key) {
        return (String) redisTemplate.opsForValue().get(key);
    }

    /**
     * 使用游标按缓存条目前缀读取数据，避免阻塞 Redis 的 KEYS 命令。
     * 遍历匹配键并去掉前缀，过滤扫描期间已失效的值。
     *
     * @param cacheName 缓存名称
     * @param entryPrefix 缓存条目前缀，空字符串表示全部条目
     * @return 去除缓存名称前缀后的键值集合
     */
    public Map<String, ?> scanPureAll(String cacheName, String entryPrefix) {
        String cachePrefix = cacheName + "::";
        String safeEntryPrefix = entryPrefix == null ? "" : entryPrefix;
        ScanOptions options = ScanOptions.scanOptions()
                .match(cachePrefix + safeEntryPrefix + "*")
                .count(500)
                .build();
        Map<String, Object> result = new LinkedHashMap<>();
        try (Cursor<Object> cursor = redisTemplate.scan(options)) {
            cursor.forEachRemaining(item -> {
                String storedKey = String.valueOf(item);

                // 忽略不属于本次扫描前缀的键
                if (!storedKey.startsWith(cachePrefix)) {
                    return;
                }
                Object value = redisTemplate.opsForValue().get(storedKey);

                // 文本值需要先恢复为业务对象
                if (value instanceof String text) {
                    result.put(storedKey.substring(cachePrefix.length()), JsonUtil.parse(text, Map.class));
                }
                // 保留仍存在的缓存条目，跳过扫描期间已过期的值
                else if (value != null) {
                    result.put(storedKey.substring(cachePrefix.length()), value);
                }
            });
        }
        return result;
    }

    /**
     * 写入以毫秒计时的字符串缓存。
     * 保留既有令牌和预取缓存的毫秒精度。
     */
    public void setForTimeMS(String key, String value, long time) {
        setForTimeCustom(key, value, time, TimeUnit.MILLISECONDS);
    }

    /**
     * 写入以分钟计时的字符串缓存。
     * 使用统一入口按分钟换算过期时间。
     */
    public void setForTimeMIN(String key, String value, long time) {
        setForTimeCustom(key, value, time, TimeUnit.MINUTES);
    }

    /**
     * 按指定时间单位写入字符串缓存。
     * 写入值时同时设置有效期，避免分步更新留下永久键。
     */
    public void setForTimeCustom(String key, String value, long time, TimeUnit type) {
        redisTemplate.opsForValue().set(key, value, Expiration.from(time, type));
    }

    /**
     * 刷新已有键的有效期。
     * 非正时长立即失效，正时长不足一毫秒时按一毫秒处理。
     */
    public boolean expire(String key, long time, TimeUnit type) {
        // 非正时长沿用立即过期语义，避免 -1 被解释为永久有效。正时长至少保留一毫秒。
        long millis = time <= 0 ? 0 : Math.max(1L, type.toMillis(time));
        return redisTemplate.boundValueOps(key).expire(Expiration.milliseconds(millis));
    }
}
