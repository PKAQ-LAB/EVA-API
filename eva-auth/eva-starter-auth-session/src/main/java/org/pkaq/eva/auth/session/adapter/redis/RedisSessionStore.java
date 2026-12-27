package org.pkaq.eva.auth.session.adapter.redis;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.model.SessionDecision;
import org.pkaq.eva.auth.session.model.SessionKey;
import org.pkaq.eva.auth.session.model.SessionRecord;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.pkaq.eva.core.util.json.JsonUtil;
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

/**
 * Spring Session 保存唯一的设备会话；批量撤销标记只用于失效已有登录。
 */
@Component
public class RedisSessionStore implements IAuthSessionStore {
    private static final String NAMESPACE = "eva:{spring-session}";
    private static final String KEY_PREFIX = NAMESPACE + ":sessions:";
    private static final String EPOCH_PREFIX = NAMESPACE + ":revocations:";
    private static final SessionDecision INVALID = new SessionDecision("invalid", null, null);

    // Redis 字符串操作模板
    private final StringRedisTemplate strings;

    // 会话数据的 Redis 对象读写模板
    private final RedisTemplate<String, Object> data = new RedisTemplate<>();

    // 设备会话存储服务
    private final RedisSessionRepository sessions;

    // EVA 应用配置
    private final AuthConfig config;

    /**
     * 初始化会话存储。
     * 复用 Redis 连接并配置会话键值序列化和过期策略。
     */
    public RedisSessionStore(StringRedisTemplate redis, AuthConfig config) {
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

    /**
     * 保存设备会话关联的账号、租户、权限版本及有效期约束。
     */
    private record Identity(
            // 设备会话标识
            String deviceId,
            // 发起认证的客户端通道
            String channel,
            // 设备会话所属租户 ID
            long tenant,
            // 设备会话绑定的账号 ID
            long user,
            // 会话建立时的权限版本
            long perm,
            // 签发会话时的租户数据库模式版本
            long schema,
            // 会话保存的用户资料快照
            SessionRecord.Profile profile,
            // 首次登录确定的绝对到期时间
            long absolute,
            // 会话空闲超时时长
            long idle,
            // 凭据轮换间隔
            long interval,
            // 会话撤销校验所需的版本信息
            List<String> epochs) { }

    /**
     * 建立独立设备会话。
     * 生成设备标识，记录身份快照及租户和用户的失效代次。
     */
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

                // 逐个检查会话关联的撤销标记及其有效期
                for (int i = 0; i < stampKeys.size(); i++) {
                    long ttl = remaining.get(i);

                    // 尚无撤销标记时初始化会话基准值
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

    /**
     * 读取有效会话。
     * 核验凭据、设备通道和失效代次，返回可用于认证的身份。
     */
    @Override
    public SessionDecision read(SessionKey key, String channel) {
        Session session = sessions.findById(key.wireValue());
        Identity identity = identity(session, false);

        // 拒绝无效会话和跨客户端通道使用的凭据
        if (identity == null || !identity.channel.equals(channel)) {
            return INVALID;
        }
        return decision("read", session, identity, null);
    }

    /**
     * 区分设备会话的活跃时间更新、凭据轮换与撤销操作。
     */
    private enum Operation { TOUCH, ROTATE, REVOKE }

    /**
     * 更新设备活动状态。
     * 核实会话有效性后记录最近访问，保留绝对到期限制。
     */
    @Override
    public SessionDecision touch(SessionKey key, String channel) {
        return change(key, channel, Operation.TOUCH);
    }

    /**
     * 轮换当前设备的认证凭据。
     * 校验原凭据和客户端通道，在并发保护下替换有效凭据。
     */
    @Override
    public SessionDecision rotate(SessionKey key, String channel) {
        return change(key, channel, Operation.ROTATE);
    }

    /**
     * 撤销当前设备的登录。
     * 仅使与本次凭据及客户端通道匹配的会话失效。
     */
    @Override
    public SessionRecord revoke(SessionKey key, String channel) {
        return change(key, channel, Operation.REVOKE).session();
    }

    /**
     * WATCH 防止晚到的 save 在另一个实例退出或换 ID 后写回失效会话。
     * 监视当前会话键，读取最新身份后按活动、轮换或退出执行变更。
     */
    private SessionDecision change(SessionKey key, String channel, Operation operation) {
        String id = key.wireValue();
        return watched(List.of(KEY_PREFIX + id), () -> {
            Session session = sessions.findById(id);
            Identity identity = identity(session, true);

            // 拒绝无效会话和跨客户端通道使用的凭据
            if (identity == null || !identity.channel.equals(channel)) {
                return INVALID;
            }
            return transaction(() -> {
                // 撤销操作直接删除对应会话
                if (operation == Operation.REVOKE) {
                    sessions.deleteById(id);
                    return decision("revoked", session, identity, null);
                }
                Instant now = Instant.now();
                SessionKey issued = null;

                // 活动会话到达轮换时间后才更换会话标识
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

                // 空闲期限发生变化时同步更新会话超时
                if (!session.getMaxInactiveInterval().equals(timeout)) {
                    session.setMaxInactiveInterval(timeout);
                }
                return decision(issued == null ? "active" : "rotated", session, identity, issued);
            });
        });
    }

    /**
     * 处理会话并发修改。
     * 在同一连接监视目标键，事务冲突时限次重新读取。
     */
    private <T> T watched(List<String> keys, Supplier<T> operation) {
        // 限定乐观锁冲突后的会话变更重试次数
        for (int attempt = 0; attempt < 8; attempt++) {
            var result = connected(() -> {
                data.watch(keys);
                try {
                    return operation.get();
                } finally {
                    data.unwatch();
                }
            });

            // 事务成功后立即返回本次会话处理结果
            if (result != null) {
                return result;
            }
        }
        throw new ConcurrencyFailureException("会话正在被其他请求更新");
    }

    /**
     * 还原会话身份。
     * 反序列化认证快照，并核对用户及租户的失效标记。
     */
    private Identity identity(Session session, boolean watchRevocations) {
        // 会话不存在时不恢复身份
        if (session == null) {
            return null;
        }
        var identity = JsonUtil.parse((String) session.getAttribute("identity"), Identity.class);

        // 身份缺失或已达绝对期限时禁止恢复
        if (identity == null || System.currentTimeMillis() >= identity.absolute) {
            return null;
        }
        var keys = epochKeys(identity.tenant, identity.user);

        // 变更会话前监视并发撤销操作
        if (watchRevocations) {
            data.watch(keys);
        }
        var stamps = strings.opsForValue().multiGet(keys);
        return identity.epochs.equals(stamps) ? identity : null;
    }

    /**
     * 定位批量下线标记。
     * 分别组成租户级和租户内用户级的会话代次键。
     */
    private static List<String> epochKeys(long tenant, long user) {
        return List.of(EPOCH_PREFIX + "t:" + tenant, EPOCH_PREFIX + "u:" + tenant + ":" + user);
    }

    /**
     * 使用户全部设备下线。
     * 限定租户和用户范围，阻止原有登录继续使用。
     */
    @Override
    public void removeUser(Long tenant, Long user) {
        strings.delete(EPOCH_PREFIX + "u:" + (tenant == null ? 0L : tenant) + ":" + user);
    }

    /**
     * 终止指定租户的登录。
     * 使该租户既有会话失效，不影响其他租户。
     */
    @Override
    public void removeTenant(long tenant) {
        strings.delete(EPOCH_PREFIX + "t:" + tenant);
    }

    /**
     * 汇总可见在线设备。
     * 按指定租户查找会话并整理仍可读取的记录。
     */
    @Override
    public List<SessionRecord> list(Long tenant) {
        var records = new ArrayList<SessionRecord>();
        try (var keys = strings.scan(ScanOptions.scanOptions().match(KEY_PREFIX + "*").count(500).build())) {
            keys.forEachRemaining(key -> {
                Session session = sessions.findById(key.substring(KEY_PREFIX.length()));
                Identity identity = identity(session, false);

                // 仅把符合目标租户范围的有效会话加入名单
                if (identity != null && (tenant == null || tenant == identity.tenant)) {
                    records.add(decision("read", session, identity, null).session());
                }
            });
        }
        return List.copyOf(records);
    }

    /**
     * 计算会话期限与轮换计划。
     * 结合上次活动、轮换时间和绝对期限生成当前决策。
     */
    private static SessionDecision decision(String status, Session session, Identity identity, SessionKey key) {
        long rotated = number(session, "rotated");
        long lastAccessed = session.getLastAccessedTime().toEpochMilli();
        long expires = Math.min(identity.absolute, lastAccessed + identity.idle);
        var record = new SessionRecord(identity.deviceId, identity.tenant, identity.user, identity.perm, identity.schema,
                identity.profile, session.getCreationTime().toEpochMilli(), rotated, lastAccessed, expires, identity.absolute,
                rotated + identity.interval, number(session, "generation"));
        return new SessionDecision(status, record, key);
    }

    /**
     * 读取会话时间或版本数值。
     * 把存储属性统一转换为长整型后参与期限和代次计算。
     */
    private static long number(Session session, String name) {
        return ((Number) session.getAttribute(name)).longValue();
    }

    /**
     * 让仓库使用同一条被 WATCH / MULTI 绑定的连接执行标准会话操作。
     * 让监视、读取和事务提交使用同一个连接上下文。
     */
    private <T> T connected(Supplier<T> operation) {
        return data.execute(new SessionCallback<>() {
            /**
             * 执行当前连接中的操作。
             * 把调用方传入的业务动作交给当前回调并返回结果。
             */
            @Override
            public <K, V> T execute(RedisOperations<K, V> operations) {
                return operation.get();
            }
        });
    }

    /**
     * 原子提交会话变更。
     * 开启事务后执行写入，异常时丢弃队列并识别提交冲突。
     */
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
