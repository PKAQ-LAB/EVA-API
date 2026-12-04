package org.pkaq.core.auth.session;

import org.pkaq.core.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.web.core.client.ClientInfo;

/**
 * 从 Redis 原子校验得到的会话快照，所有时间单位为 Unix 毫秒。
 * @author PKAQ
 */
public record SessionRecord(String id, long tenantId, long userId, long permVer, long schemaGeneration,
                            Profile profile, long created, long rotated, long lastAccessed, long expires, long absolute,
                            long rotateAt, long generation) {
    /** 登录成功时由服务器生成的展示信息，不参与授权判断。 */
    public record Profile(LoginUserInfoVo user, ClientInfo device) { }
}
