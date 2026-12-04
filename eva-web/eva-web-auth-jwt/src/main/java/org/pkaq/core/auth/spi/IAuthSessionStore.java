package org.pkaq.core.auth.spi;

import java.time.Duration;
import java.util.Map;

/**
 * 在线会话存储契约。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public interface IAuthSessionStore {
    /** 保存会话与剩余有效期。 */
    void save(Long tenantId, Long userId, String sessionId, Object value, Duration ttl);
    /** 读取会话。 */
    Object get(Long tenantId, Long userId, String sessionId);
    /** 仅当前通道和刷新摘要均匹配时替换摘要，保留首次登录时设定的到期时间。 */
    boolean rotate(Long tenantId, Long userId, String sessionId, String channel,
                   String expectedHash, Map<String, Object> updates);
    /** 只更新已存在会话的活动时间，不得重建已撤销会话。 */
    void touch(Long tenantId, Long userId, String sessionId, long now, long interval);
    /** 仅当前通道和凭据摘要匹配才撤销。返回 1 表示已撤销，0 表示不存在，-1 表示凭据已变化。 */
    long revoke(Long tenantId, Long userId, String sessionId, String channel, String field, String expectedHash);
    /** 删除设备会话。 */
    void remove(Long tenantId, Long userId, String sessionId);
    /** 删除用户所有会话。 */
    void removeUser(Long tenantId, Long userId);
    /** 读取租户会话；空租户表示全部租户。 */
    Map<String, Object> list(Long tenantId);
    /** 删除租户全部会话。 */
    void removeTenant(Long tenantId);
}
