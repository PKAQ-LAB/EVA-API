package org.pkaq.eva.auth.session.spi;

import java.util.List;
import org.pkaq.eva.auth.session.model.SessionDecision;
import org.pkaq.eva.auth.session.model.SessionKey;
import org.pkaq.eva.auth.session.model.SessionRecord;

/**
 * 用户会话存储契约；实现方负责原子轮换、到期判断和跨实例撤销。
 * @author PKAQ
 */
public interface IAuthSessionStore {
    /**
     * 签发绑定渠道的独立设备会话。
     * 生成设备标识，记录身份快照及租户和用户的失效代次。
     */
    SessionDecision create(String channel, long tenant, long user, long perm, long schema, SessionRecord.Profile profile);

    /**
     * 只读认证，不延长有效期。
     * 核验凭据、设备通道和失效代次，返回可用于认证的身份。
     */
    SessionDecision read(SessionKey key, String channel);

    /**
     * 请求通过权限校验后才更新最后访问时间。
     * 核实会话有效性后记录最近访问，保留绝对到期限制。
     */
    SessionDecision touch(SessionKey key, String channel);

    /**
     * 当前秘密仍有效且达到阈值时才能轮换。
     * 校验原凭据和客户端通道，在并发保护下替换有效凭据。
     */
    SessionDecision rotate(SessionKey key, String channel);

    /**
     * 仅凭当前有效会话 ID 退出，将撤销设备的信息返回给审计调用者。
     * 仅使与本次凭据及客户端通道匹配的会话失效。
     */
    SessionRecord revoke(SessionKey key, String channel);

    /**
     * 撤销租户内的账号所有会话。
     * 限定租户和用户范围，阻止原有登录继续使用。
     */
    void removeUser(Long tenantId, Long userId);

    /**
     * 撤销指定租户的全部存量会话。
     * 使该租户既有会话失效，不影响其他租户。
     */
    void removeTenant(long tenantId);

    /**
     * 按授权范围查询在线设备。
     * 按指定租户查找会话并整理仍可读取的记录。
     */
    List<SessionRecord> list(Long tenantId);
}
