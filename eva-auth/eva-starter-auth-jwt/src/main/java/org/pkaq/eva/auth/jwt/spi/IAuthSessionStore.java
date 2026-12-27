package org.pkaq.eva.auth.jwt.spi;

import java.time.Duration;
import java.util.Map;

/**
 * 在线会话存储契约。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public interface IAuthSessionStore {
    /**
     * 保存会话与剩余有效期。
     * 按租户、用户和会话标识保存凭据快照并设置生存时间。
     */
    void save(Long tenantId, Long userId, String sessionId, Object value, Duration ttl);
    /**
     * 读取会话。
     * 按完整会话键查找记录，避免不同终端共用状态。
     */
    Object get(Long tenantId, Long userId, String sessionId);
    /**
     * 仅当前通道和刷新摘要均匹配时替换摘要，保留首次登录时设定的到期时间。
     * 校验原凭据和客户端通道，在并发保护下替换有效凭据。
     */
    boolean rotate(Long tenantId, Long userId, String sessionId, String channel,
                   String expectedHash, Map<String, Object> updates);
    /**
     * 只更新已存在会话的活动时间，不得重建已撤销会话。
     * 核实会话有效性后记录最近访问，保留绝对到期限制。
     */
    void touch(Long tenantId, Long userId, String sessionId, long now, long interval);
    /**
     * 仅当前通道和凭据摘要匹配才撤销。返回 1 表示已撤销，0 表示不存在，-1 表示凭据已变化。
     * 仅使与本次凭据及客户端通道匹配的会话失效。
     */
    long revoke(Long tenantId, Long userId, String sessionId, String channel, String field, String expectedHash);
    /**
     * 删除设备会话。
     * 用租户、用户和会话标识精确定位待移除记录。
     */
    void remove(Long tenantId, Long userId, String sessionId);
    /**
     * 删除用户所有会话。
     * 限定租户和用户范围，阻止原有登录继续使用。
     */
    void removeUser(Long tenantId, Long userId);
    /**
     * 读取租户会话；空租户表示全部租户。
     * 按指定租户查找会话并整理仍可读取的记录。
     */
    Map<String, Object> list(Long tenantId);
    /**
     * 删除租户全部会话。
     * 使该租户既有会话失效，不影响其他租户。
     */
    void removeTenant(Long tenantId);
}
