package org.pkaq.eva.cache.config;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/**
 * 核对缓存模板的实际字节格式，无需连接 Redis。
 */
class RedisJsonTest {
    /**
     * 验证业务时间、计数器和字符串快照的存储规则。
     * 旧快照先由缓存层解包，再由业务工具读取带小数秒的时间。
     */
    @Test
    @SuppressWarnings("unchecked")
    void preservesNumericCountersAndNestedSnapshots() {
        var template = new RedisConfiguration(new EvaCacheProperties())
                .redisTemplate(mock(RedisConnectionFactory.class));
        var serializer = (RedisSerializer<Object>) template.getValueSerializer();
        var time = LocalDateTime.of(2026, 12, 15, 8, 15, 0, 123000000);
        assertEquals("\"2026-12-15 08:15:00\"", new String(serializer.serialize(time), StandardCharsets.UTF_8));
        assertEquals("123", new String(serializer.serialize(123L), StandardCharsets.UTF_8));
        byte[] old = "\"{\\\"time\\\":\\\"2026-12-15T08:15:00.123\\\"}\"".getBytes(StandardCharsets.UTF_8);
        String snapshot = (String) serializer.deserialize(old);
        assertEquals(time, JsonUtil.parse(JsonUtil.readTree(snapshot).get("time").toString(), LocalDateTime.class));
        assertEquals(snapshot, serializer.deserialize(serializer.serialize(snapshot)));
    }
}
