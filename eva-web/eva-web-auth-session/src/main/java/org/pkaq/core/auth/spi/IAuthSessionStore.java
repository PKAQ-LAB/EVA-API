package org.pkaq.core.auth.spi;

import org.pkaq.core.auth.session.SessionDecision;
import org.pkaq.core.auth.session.SessionKey;
import org.pkaq.core.auth.session.SessionRecord;

import java.util.List;

/**
 * 用户会话存储契约；实现方负责原子轮换、到期判断和跨实例撤销。
 * @author PKAQ
 */
public interface IAuthSessionStore {
    /** 签发绑定渠道的独立设备会话。 */
    SessionDecision create(String channel, long tenant, long user, long perm, long schema, SessionRecord.Profile profile);

    /** 只读认证，不延长有效期。 */
    SessionDecision read(SessionKey key, String channel);

    /** 请求通过权限校验后才更新最后访问时间。 */
    SessionDecision touch(SessionKey key, String channel);

    /** 当前秘密仍有效且达到阈值时才能轮换。 */
    SessionDecision rotate(SessionKey key, String channel);

    /** 仅凭当前有效会话 ID 退出，将撤销设备的信息返回给审计调用者。 */
    SessionRecord revoke(SessionKey key, String channel);

    /** 撤销租户内的账号所有会话。 */
    void removeUser(Long tenantId, Long userId);

    /** 撤销指定租户的全部存量会话。 */
    void removeTenant(long tenantId);

    /** 按授权范围查询在线设备。 */
    List<SessionRecord> list(Long tenantId);
}
