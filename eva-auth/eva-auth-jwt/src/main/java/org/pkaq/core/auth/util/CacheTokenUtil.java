package org.pkaq.core.auth.util;

import org.springframework.beans.factory.annotation.Value;
import jakarta.servlet.http.HttpServletRequest;
import org.pkaq.core.auth.spi.IAuthSessionStore;
import org.pkaq.core.jwt.JwtUtil;
import org.pkaq.core.properties.Jwt;
import org.pkaq.web.core.client.ClientInfo;
import org.pkaq.web.core.client.ClientInfoResolver;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Date;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * @author PKAQ
 */
@Component
public class CacheTokenUtil {

    private static final String ACCESS_TOKEN_HASH = "accessTokenHash";
    private static final String REFRESH_TOKEN_HASH = "refreshTokenHash";
    private static final String SESSION_EXPIRE_AT = "sessionExpireAt";

    private final JwtUtil jwtUtil;

    private final IAuthSessionStore sessionStore;

    private final ClientInfoResolver clientInfoResolver;

    private final Duration sessionTtl;

    private final Duration activityUpdateInterval;

    public CacheTokenUtil(JwtUtil jwtUtil,
                          IAuthSessionStore sessionStore,
                          ClientInfoResolver clientInfoResolver,
                          Jwt jwt,
                          @Value("${eva.client-info.activity-update-interval-seconds:60}") long activityUpdateSeconds) {
        this.jwtUtil = jwtUtil;
        this.sessionStore = sessionStore;
        this.clientInfoResolver = clientInfoResolver;
        this.sessionTtl = Duration.ofMillis(jwt.getBravoTtl());
        this.activityUpdateInterval = Duration.ofSeconds(
                Math.max(1L, activityUpdateSeconds));
    }

    /**
     * 构造token缓存的value
     */
    public Map<String, Object> buildCacheValue(HttpServletRequest request,
                                               Long uid,
                                               String accessToken,
                                               String refreshToken) {
        boolean nativeClient = request.getRequestURI().equals(request.getContextPath() + "/auth/native/login");
        return buildCacheValue(request, uid, accessToken, refreshToken, nativeClient);
    }

    /** 按认证入口明确指定的通道保存会话。 */
    public Map<String, Object> buildCacheValue(HttpServletRequest request, Long uid, String accessToken,
                                               String refreshToken, boolean nativeClient) {
        Map<String, Object> value = new LinkedHashMap<>();
        ClientInfo clientInfo = clientInfoResolver.resolve(request);
        value.put("channel", nativeClient ? "native" : "web");
        value.put("device", clientInfo.deviceType());
        value.put("version", clientInfo.clientVersion());
        value.put("ip", clientInfo.ip());
        value.put("deviceModel", clientInfo.deviceModel());
        value.put("osName", clientInfo.osName());
        value.put("osVersion", clientInfo.osVersion());
        value.put("browserName", clientInfo.browserName());
        value.put("browserVersion", clientInfo.browserVersion());
        value.put("deviceFingerprint", clientInfo.fingerprint());
        value.put("issuedAt", jwtUtil.getIssuedAt(accessToken));
        value.put("refreshAfter", jwtUtil.getExpirationDateFromToken(accessToken).getTime());
        value.put("expireAt", jwtUtil.getExpirationDateFromToken(accessToken));
        value.put("loginTime", System.currentTimeMillis());
        value.put("lastActiveAt", System.currentTimeMillis());
        // 使用独立缓存字段，避免把旧会话中的用户ID误认为账号。
        value.put("loginAccount", jwtUtil.getAccount(accessToken));
        value.put(ACCESS_TOKEN_HASH, hash(accessToken));
        value.put(REFRESH_TOKEN_HASH, hash(refreshToken));
        Date refreshExpireAt = jwtUtil.getExpirationDateFromToken(refreshToken);
        value.put(SESSION_EXPIRE_AT, refreshExpireAt == null
                ? System.currentTimeMillis() + sessionTtl.toMillis()
                : refreshExpireAt.getTime());
        return value;
    }

    /**
     * 持久化 token
     *
     * @param key
     * @param value
     */
    public void saveToken(Long tenantId, Long userId, String sessionId, Object value) {
        this.sessionStore.save(tenantId, userId, sessionId, value, remainingTtl(value));
    }

    public void saveToken(Long userId, String sessionId, Object value) {
        saveToken(0L, userId, sessionId, value);
    }


    /***
     * 获取所有的token
     * @return
     */
    public Map<?, ?> getAllToken() {
        return getTokens(null);
    }

    /**
     * 按可信租户范围读取在线会话。
     *
     * @param tenantId 租户ID；null 表示平台全局范围
     * @return 逻辑缓存键到会话元数据的映射
     */
    public Map<?, ?> getTokens(Long tenantId) {
        return this.sessionStore.list(tenantId);
    }

    /**
     * 获取token缓存
     *
     * @param uid
     * @return
     */
    public Object getToken(Long tenantId, Long userId, String sessionId) {
        return this.sessionStore.get(tenantId, userId, sessionId);
    }

    public Object getToken(Long userId, String sessionId) {
        return getToken(0L, userId, sessionId);
    }

    /**
     * 校验当前 access token 是否属于指定会话。
     */
    public boolean matchesAccessToken(Long tenantId, Long userId, String sessionId, String token) {
        return matchesToken(getToken(tenantId, userId, sessionId), ACCESS_TOKEN_HASH, token);
    }

    /**
     * 校验当前 refresh token 是否属于指定会话。
     */
    public boolean matchesRefreshToken(Long tenantId, Long userId, String sessionId, String token) {
        return matchesToken(getToken(tenantId, userId, sessionId), REFRESH_TOKEN_HASH, token);
    }

    /** 凭服务端签发通道及当前 RT 摘要原子轮换，固定首次登录时的绝对期限。 */
    public boolean rotate(Long tenantId, Long userId, String sessionId, String channel,
                          String previousRefresh, String access, String refresh) {
        return sessionStore.rotate(tenantId, userId, sessionId, channel, hash(previousRefresh), Map.of(
                ACCESS_TOKEN_HASH, hash(access), REFRESH_TOKEN_HASH, hash(refresh),
                "issuedAt", jwtUtil.getIssuedAt(access), "expireAt", jwtUtil.getExpirationDateFromToken(access),
                "refreshAfter", jwtUtil.getExpirationDateFromToken(access).getTime()));
    }

    /** 在服务端验证请求携带凭据的签发通道。 */
    public boolean matchesChannelToken(Long tenantId, Long userId, String sessionId, String channel,
                                       String token, boolean refresh) {
        Object stored = getToken(tenantId, userId, sessionId);
        return stored instanceof Map<?, ?> value && channel.equals(value.get("channel"))
                && matchesToken(value, refresh ? REFRESH_TOKEN_HASH : ACCESS_TOKEN_HASH, token);
    }

    /** 按签发通道、当前设备和实际收到的凭据原子撤销。 */
    public long revoke(Long tenantId, Long userId, String sessionId, String channel, String credential, boolean refresh) {
        return sessionStore.revoke(tenantId, userId, sessionId, channel,
                refresh ? REFRESH_TOKEN_HASH : ACCESS_TOKEN_HASH, hash(credential));
    }

    /** 原子更新活动时间，不延长有效期。 */
    public void touchSession(Long tenantId, Long userId, String sessionId) {
        sessionStore.touch(tenantId, userId, sessionId, System.currentTimeMillis(), activityUpdateInterval.toMillis());
    }

    /**
     * 从缓存中清除token
     *
     * @param key
     */
    public void removeToken(String key) {
        String[] keyParts = key == null ? new String[0] : key.split(":", 3);
        if (keyParts.length == 3) {
            this.sessionStore.remove(Long.valueOf(keyParts[0]), Long.valueOf(keyParts[1]), keyParts[2]);
        }
    }

    /**
     * 从缓存中按用户 ID 清除 token（与 saveToken(Long) 配对）
     * 用于冻结用户 / 冻结租户下用户时立即踢下线
     *
     * @param uid 用户 ID
     */
    public void removeToken(Long uid) {
        removeToken(0L, uid);
    }

    public void removeToken(Long tenantId, Long userId) {
        if (userId != null) {
            this.sessionStore.removeUser(tenantId, userId);
        }
    }

    /**
     * 删除指定设备会话。
     */
    public void removeToken(Long tenantId, Long userId, String sessionId) {
        if (userId != null && sessionId != null && !sessionId.isBlank()) {
            this.sessionStore.remove(tenantId, userId, sessionId);
        }
    }

    /**
     * 批量按用户 ID 清除 token
     *
     * @param uids 用户 ID 集合
     */
    public void removeTokens(java.util.Collection<Long> uids) {
        removeTokens(0L, uids);
    }

    public void removeTokens(Long tenantId, java.util.Collection<Long> uids) {
        if (uids == null || uids.isEmpty()) {
            return;
        }
        for (Long uid : uids) {
            removeToken(tenantId, uid);
        }
    }

    public void removeTenantTokens(Long tenantId) {
        this.sessionStore.removeTenant(tenantId);
    }

    private boolean matchesToken(Object stored, String key, String token) {
        if (!(stored instanceof Map<?, ?> value) || token == null || token.isBlank()) {
            return false;
        }
        Object expected = value.get(key);
        if (expected == null) {
            return false;
        }
        return MessageDigest.isEqual(String.valueOf(expected).getBytes(StandardCharsets.UTF_8),
                hash(token).getBytes(StandardCharsets.UTF_8));
    }

    private Duration remainingTtl(Object value) {
        if (value instanceof Map<?, ?> map) {
            Object expireAt = map.get(SESSION_EXPIRE_AT);
            if (expireAt instanceof Number number) {
                long remaining = number.longValue() - System.currentTimeMillis();
                return Duration.ofMillis(Math.max(1L, remaining));
            }
        }
        return sessionTtl;
    }

    private String hash(String token) {
        if (token == null || token.isBlank()) {
            return "";
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("当前JVM不支持SHA-256", exception);
        }
    }

}
