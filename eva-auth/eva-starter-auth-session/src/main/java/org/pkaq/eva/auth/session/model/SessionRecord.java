package org.pkaq.eva.auth.session.model;

import org.pkaq.eva.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.eva.web.client.ClientInfo;

/**
 * 从 Redis 原子校验得到的会话快照，所有时间单位为 Unix 毫秒。
 * @author PKAQ
 */
public record SessionRecord(
        // 设备会话记录标识
        String id,
        // 数据所属租户 ID
        long tenantId,
        // 用户账号 ID
        long userId,
        // 账号权限版本号
        long permVer,
        // 租户数据库模式的版本号
        long schemaGeneration,
        // 会话保存的用户资料快照
        Profile profile,
        // 会话建立时间
        long created,
        // 最近一次凭据轮换时间
        long rotated,
        // 最近一次访问时间
        long lastAccessed,
        // 会话到期时间
        long expires,
        // 首次登录确定的绝对到期时间
        long absolute,
        // 下次应轮换凭据的时间戳
        long rotateAt,
        // 会话凭据轮换代次
        long generation) {
    /**
     * 登录成功时由服务器生成的展示信息，不参与授权判断。
     */
    public record Profile(
            // 会话中保存的登录用户资料
            LoginUserInfoVo user,
            // 登录设备类型
            ClientInfo device) { }
}
