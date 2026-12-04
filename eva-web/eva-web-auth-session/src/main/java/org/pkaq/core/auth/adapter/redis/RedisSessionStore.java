package org.pkaq.core.auth.adapter.redis;

import org.pkaq.core.auth.session.SessionDecision;
import org.pkaq.core.auth.session.SessionKey;
import org.pkaq.core.auth.session.SessionRecord;
import org.pkaq.core.auth.spi.IAuthSessionStore;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.util.json.JsonUtil;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.session.FlushMode;
import org.springframework.session.Session;
import org.springframework.session.data.redis.RedisSessionRepository;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Spring Session 保存唯一的设备会话；批量撤销标记只用于失效已有登录。 */
@Component
public class RedisSessionStore implements IAuthSessionStore {
    private static final String NAMESPACE = "eva:{spring-session}";
    private static final String KEY_PREFIX = NAMESPACE + ":sessions:";
    private static final String EPOCH_PREFIX = NAMESPACE + ":revocations:";
    private static final SessionDecision INVALID = new SessionDecision("invalid", null, null);

    private final StringRedisTemplate strings;
    private final RedisTemplate<String, Object> data = new RedisTemplate<>();
    private final RedisSessionRepository sessions;
    private final EvaConfig config;

    public RedisSessionStore(StringRedisTemplate redis, EvaConfig config) {
        this.config = config;
        strings = redis;
        data.setConnectionFactory(redis.getRequiredConnectionFactory());
        data.setKeySerializer(RedisSerializer.string());
        data.setHashKeySerializer(RedisSerializer.string());
        data.setHashValueSerializer(new JacksonJsonRedisSerializer<>(Object.class));
        data.afterPropertiesSet();
        sessions = new RedisSessionRepository(data);
        sessions.setRedisKeyNamespace(NAMESPACE);
        // Spring Session 的属性和到期写入均加入调用方的同一个 Redis 事务。
        sessions.setFlushMode(FlushMode.IMMEDIATE);
    }

    private record Identity(String deviceId, String channel, long tenant, long user, long perm, long schema,
                            SessionRecord.Profile profile, long absolute, long idle, long interval,
                            List<String> epochs) { }

    @Override
    public SessionDecision create(String channel, long tenant, long user, long perm, long schema,
                                  SessionRecord.Profile profile) {
        String device = UUID.randomUUID().toString();
        var stampKeys = epochKeys(tenant, user);
        var policy = config.getAuth().getSession();
        return watched(stampKeys, () -> {
            var epochs = new ArrayList<>(strings.opsForValue().multiGet(stampKeys));
            long sampledAt = System.currentTimeMillis();
            var remaining = stampKeys.stream().map(key -> strings.getExpire(key, TimeUnit.MILLISECONDS)).toList();
            return transaction(() -> {
                Session session = sessions.createSession();
                long created = session.getCreationTime().toEpochMilli();
                long lifetime = policy.getAbsoluteTimeout().toMillis();
                long absolute = created + lifetime;
                for (int i = 0; i < stampKeys.size(); i++) {
                    long ttl = remaining.get(i);
                    if (epochs.get(i) == null) {
                        epochs.set(i, device);
                    }
                    // 由所有依赖此标记的设备共享；短会话不得缩短长会话的有效期。
                    if (ttl < 0 || sampledAt + ttl < absolute) {
                        strings.opsForValue().set(stampKeys.get(i), epochs.get(i),
                                Duration.ofMillis(Math.max(ttl, lifetime)));
                    }
                }
                var identity = new Identity(device, channel, tenant, user, perm, schema, profile,
                        absolute, policy.getIdleTimeout().toMillis(),
                        policy.getRotationInterval().toMillis(), epochs);
                session.setAttribute("identity", JsonUtil.toJson(identity));
                session.setAttribute("rotated", created);
                session.setAttribute("generation", 1L);
                session.setMaxInactiveInterval(policy.getIdleTimeout());
                return decision("create", session, identity, SessionKey.parse(session.getId()));
            });
        });
    }

    @Override
    public SessionDecision read(SessionKey key, String channel) {
        Session session = sessions.findById(key.wireValue());
        Identity identity = identity(session, false);
        if (identity == null || !identity.channel.equals(channel)) {
            return INVALID;
        }
        return decision("read", session, identity, null);
    }

    private enum Operation { TOUCH, ROTATE, REVOKE }

    @Override
    public SessionDecision touch(SessionKey key, String channel) {
        return change(key, channel, Operation.TOUCH);
    }

    @Override
    public SessionDecision rotate(SessionKey key, String channel) {
        return change(key, channel, Operation.ROTATE);
    }

    @Override
    public SessionRecord revoke(SessionKey key, String channel) {
        return change(key, channel, Operation.REVOKE).session();
    }

    /** WATCH 防止晚到的 save 在另一个实例退出或换 ID 后写回失效会话。 */
    private SessionDecision change(SessionKey key, String channel, Operation operation) {
        String id = key.wireValue();
        return watched(List.of(KEY_PREFIX + id), () -> {
            Session session = sessions.findById(id);
            Identity identity = identity(session, true);
            if (identity == null || !identity.channel.equals(channel)) {
                return INVALID;
            }
            return transaction(() -> {
                if (operation == Operation.REVOKE) {
                    sessions.deleteById(id);
                    return decision("revoked", session, identity, null);
                }
                Instant now = Instant.now();
                SessionKey issued = null;
                if (operation == Operation.ROTATE
                        && now.toEpochMilli() >= number(session, "rotated") + identity.interval) {
                    issued = SessionKey.parse(session.changeSessionId());
                    session.setAttribute("rotated", now.toEpochMilli());
                    session.setAttribute("generation", number(session, "generation") + 1);
                }
                session.setLastAccessedTime(now);
                // Redis 按整秒过期；身份检查同时按毫秒执行绝对期限。
                long remaining = Math.min(identity.idle, identity.absolute - now.toEpochMilli());
                var timeout = Duration.ofSeconds(Math.max(1, Math.ceilDiv(remaining, 1000L)));
                if (!session.getMaxInactiveInterval().equals(timeout)) {
                    session.setMaxInactiveInterval(timeout);
                }
                return decision(issued == null ? "active" : "rotated", session, identity, issued);
            });
        });
    }

    private <T> T watched(List<String> keys, Supplier<T> operation) {
        for (int attempt = 0; attempt < 8; attempt++) {
            var result = connected(() -> {
                data.watch(keys);
                try {
                    return operation.get();
                } finally {
                    data.unwatch();
                }
            });
            if (result != null) {
                return result;
            }
        }
        throw new ConcurrencyFailureException("会话正在被其他请求更新");
    }

    private Identity identity(Session session, boolean watchRevocations) {
        if (session == null) {
            return null;
        }
        var identity = JsonUtil.parse((String) session.getAttribute("identity"), Identity.class);
        if (identity == null || System.currentTimeMillis() >= identity.absolute) {
            return null;
        }
        var keys = epochKeys(identity.tenant, identity.user);
        if (watchRevocations) {
            data.watch(keys);
        }
        var stamps = strings.opsForValue().multiGet(keys);
        return identity.epochs.equals(stamps) ? identity : null;
    }

    private static List<String> epochKeys(long tenant, long user) {
        return List.of(EPOCH_PREFIX + "t:" + tenant, EPOCH_PREFIX + "u:" + tenant + ":" + user);
    }

    @Override
    public void removeUser(Long tenant, Long user) {
        strings.delete(EPOCH_PREFIX + "u:" + (tenant == null ? 0L : tenant) + ":" + user);
    }

    @Override
    public void removeTenant(long tenant) {
        strings.delete(EPOCH_PREFIX + "t:" + tenant);
    }

    @Override
    public List<SessionRecord> list(Long tenant) {
        var records = new ArrayList<SessionRecord>();
        try (var keys = strings.scan(ScanOptions.scanOptions().match(KEY_PREFIX + "*").count(500).build())) {
            keys.forEachRemaining(key -> {
                Session session = sessions.findById(key.substring(KEY_PREFIX.length()));
                Identity identity = identity(session, false);
                if (identity != null && (tenant == null || tenant == identity.tenant)) {
                    records.add(decision("read", session, identity, null).session());
                }
            });
        }
        return List.copyOf(records);
    }

    private static SessionDecision decision(String status, Session session, Identity identity, SessionKey key) {
        long rotated = number(session, "rotated");
        long lastAccessed = session.getLastAccessedTime().toEpochMilli();
        long expires = Math.min(identity.absolute, lastAccessed + identity.idle);
        var record = new SessionRecord(identity.deviceId, identity.tenant, identity.user, identity.perm, identity.schema,
                identity.profile, session.getCreationTime().toEpochMilli(), rotated, lastAccessed, expires, identity.absolute,
                rotated + identity.interval, number(session, "generation"));
        return new SessionDecision(status, record, key);
    }

    private static long number(Session session, String name) {
        return ((Number) session.getAttribute(name)).longValue();
    }

    /** 让仓库使用同一条被 WATCH / MULTI 绑定的连接执行标准会话操作。 */
    private <T> T connected(Supplier<T> operation) {
        return data.execute(new SessionCallback<>() {
            @Override
            public <K, V> T execute(RedisOperations<K, V> operations) {
                return operation.get();
            }
        });
    }

    private <T> T transaction(Supplier<T> operation) {
        data.multi();
        T result;
        try {
            result = operation.get();
        } catch (RuntimeException exception) {
            data.discard();
            throw exception;
        }
        return data.exec().isEmpty() ? null : result;
    }
}
