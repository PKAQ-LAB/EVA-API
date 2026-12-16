package org.pkaq.core.auth.adapter.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Component;

import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Redis 在线会话状态存储。
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class RedisSessionStore implements org.pkaq.core.auth.spi.IAuthSessionStore {

    private static final String KEY_PREFIX = "eva:session:";

    // 在同一 Redis 键内比较并替换，活动更新和撤销均不能使旧凭据重新有效。
    private static final DefaultRedisScript<Long> ROTATE = new DefaultRedisScript<>("""
            redis.replicate_commands()
            local raw = redis.call('GET', KEYS[1])
            if not raw then return 0 end
            local entry = cjson.decode(raw)
            if entry.channel ~= cjson.decode(ARGV[1]) or entry.refreshTokenHash ~= cjson.decode(ARGV[2]) then
                return 0
            end
            local clock = redis.call('TIME')
            local now = tonumber(clock[1]) * 1000 + math.floor(tonumber(clock[2]) / 1000)
            if not entry.refreshAfter or now < entry.refreshAfter or now >= entry.sessionExpireAt then return 0 end
            entry.previousRefreshHash = entry.refreshTokenHash
            for field, value in pairs(cjson.decode(ARGV[3])) do entry[field] = value end
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl <= 0 then return 0 end
            redis.call('SET', KEYS[1], cjson.encode(entry), 'PX', ttl)
            return 1
            """, Long.class);

    private static final DefaultRedisScript<Long> REVOKE = new DefaultRedisScript<>("""
            local raw = redis.call('GET', KEYS[1])
            if not raw then return 0 end
            local entry = cjson.decode(raw)
            local field, expected = cjson.decode(ARGV[2]), cjson.decode(ARGV[3])
            if entry.channel ~= cjson.decode(ARGV[1]) then return -1 end
            if entry[field] ~= expected and (field ~= 'refreshTokenHash' or entry.previousRefreshHash ~= expected) then
                return -1
            end
            return redis.call('DEL', KEYS[1])
            """, Long.class);

    private static final DefaultRedisScript<Long> TOUCH = new DefaultRedisScript<>("""
            local raw = redis.call('GET', KEYS[1])
            if not raw then return 0 end
            local entry = cjson.decode(raw)
            local now = tonumber(ARGV[1])
            if now - (entry.lastActiveAt or 0) < tonumber(ARGV[2]) then return 0 end
            entry.lastActiveAt = now
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl <= 0 then return 0 end
            redis.call('SET', KEYS[1], cjson.encode(entry), 'PX', ttl)
            return 1
            """, Long.class);

    private final RedisTemplate<Object, Object> redisTemplate;

    /**
     * 保存在线会话。
     *
     * @param tenantId 租户ID
     * @param userId 用户ID
     * @param sessionId 会话标识
     * @param value 会话元数据
     * @param ttl 有效时间
     */
    public void save(Long tenantId, Long userId, String sessionId, Object value, Duration ttl) {
        redisTemplate.opsForValue().set(storageKey(tenantId, userId, sessionId), value, ttl);
    }

    /**
     * 获取在线会话。
     *
     * @param tenantId 租户ID
     * @param userId 用户ID
     * @param sessionId 会话标识
     * @return 会话元数据
     */
    public Object get(Long tenantId, Long userId, String sessionId) {
        return redisTemplate.opsForValue().get(storageKey(tenantId, userId, sessionId));
    }

    @Override
    public boolean rotate(Long tenantId, Long userId, String sessionId, String channel,
                          String expectedHash, Map<String, Object> updates) {
        return Long.valueOf(1).equals(redisTemplate.execute(ROTATE,
                List.of(storageKey(tenantId, userId, sessionId)), channel, expectedHash, updates));
    }

    @Override
    public long revoke(Long tenantId, Long userId, String sessionId, String channel, String field, String expectedHash) {
        return java.util.Objects.requireNonNull(redisTemplate.execute(REVOKE,
                List.of(storageKey(tenantId, userId, sessionId)), channel, field, expectedHash));
    }

    @Override
    public void touch(Long tenantId, Long userId, String sessionId, long now, long interval) {
        redisTemplate.execute(TOUCH, List.of(storageKey(tenantId, userId, sessionId)), now, interval);
    }

    /**
     * 删除在线会话。
     *
     * @param tenantId 租户ID
     * @param userId 用户ID
     * @param sessionId 会话标识
     */
    public void remove(Long tenantId, Long userId, String sessionId) {
        redisTemplate.delete(storageKey(tenantId, userId, sessionId));
    }

    /**
     * 删除指定用户的全部设备会话。
     *
     * @param tenantId 租户ID
     * @param userId 用户ID
     */
    public void removeUser(Long tenantId, Long userId) {
        scan(storageKeyPrefix(tenantId, userId) + "*").keySet().forEach(this::removeLogicalKey);
    }

    /**
     * 按租户读取在线会话，tenantId 为空时读取全部租户。
     *
     * @param tenantId 租户ID
     * @return 逻辑会话键到元数据的映射
     */
    public Map<String, Object> list(Long tenantId) {
        String tenantPrefix = tenantId == null ? "" : trustedTenantId(tenantId) + ":";
        return scan(KEY_PREFIX + tenantPrefix + "*");
    }

    private Map<String, Object> scan(String pattern) {
        ScanOptions options = ScanOptions.scanOptions()
                .match(pattern)
                .count(500)
                .build();
        Map<String, Object> sessions = new LinkedHashMap<>();
        try (Cursor<Object> cursor = redisTemplate.scan(options)) {
            cursor.forEachRemaining(item -> addSession(sessions, item));
        }
        return sessions;
    }

    /**
     * 删除指定租户的全部会话。
     *
     * @param tenantId 租户ID
     */
    public void removeTenant(Long tenantId) {
        list(tenantId).keySet().forEach(this::removeLogicalKey);
    }

    private void addSession(Map<String, Object> sessions, Object item) {
        String storedKey = String.valueOf(item);
        if (!storedKey.startsWith(KEY_PREFIX)) {
            return;
        }
        Object value = redisTemplate.opsForValue().get(storedKey);
        if (value != null) {
            sessions.put(storedKey.substring(KEY_PREFIX.length()), value);
        }
    }

    private void removeLogicalKey(String logicalKey) {
        redisTemplate.delete(KEY_PREFIX + logicalKey);
    }

    private String storageKey(Long tenantId, Long userId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("会话标识不能为空");
        }
        return storageKeyPrefix(tenantId, userId) + sessionId;
    }

    private String storageKeyPrefix(Long tenantId, Long userId) {
        return KEY_PREFIX + trustedTenantId(tenantId) + ":" + userId + ":";
    }

    private long trustedTenantId(Long tenantId) {
        return tenantId == null ? 0L : tenantId;
    }
}
