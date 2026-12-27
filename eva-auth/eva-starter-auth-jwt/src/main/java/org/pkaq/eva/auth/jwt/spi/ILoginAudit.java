package org.pkaq.eva.auth.jwt.spi;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 登录审计写入契约。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public interface ILoginAudit {
    /**
     * 记录成功登录。
     * 保存已认证身份、登录时姓名及设备信息，并关联本次会话。
     */
    void saveSuccess(HttpServletRequest request, Long tenantId, Long userId, String account, String sessionId);

    /**
     * 登录成功时保存真实档案姓名，兼容仅实现原签名的审计服务。
     * 保存已认证身份、登录时姓名及设备信息，并关联本次会话。
     */
    default void saveSuccess(HttpServletRequest request, Long tenantId, Long userId, String account,
                             String sessionId, String userName) {
        saveSuccess(request, tenantId, userId, account, sessionId);
    }

    /**
     * 记录失败登录。
     * 从请求提取可确认的账号和租户信息，保留失败原因。
     */
    void saveFailure(HttpServletRequest request, String failReason);
    /**
     * 记录当前用户退出。
     * 依据本次退出所对应的身份和会话关闭登录记录。
     */
    void saveLogout(HttpServletRequest request, String sessionId, String logoutReason);
    /**
     * 记录可信令牌身份退出。
     * 依据本次退出所对应的身份和会话关闭登录记录。
     */
    void saveLogout(HttpServletRequest request, Long tenantId, Long userId, String account,
                    String sessionId, String logoutReason);
    /**
     * 兼容无会话标识的退出。
     * 依据本次退出所对应的身份和会话关闭登录记录。
     */
    void saveLogout(HttpServletRequest request);
    /**
     * 关闭指定会话的审计记录。
     * 核对租户、用户和会话标识，缺少定位条件时不做批量更新。
     */
    void closeSession(Long tenantId, Long userId, String sessionId, String logoutReason);
    /**
     * 轮换会话标识。
     * 替换关联的会话标识，使后续退出仍能找到同一次登录。
     */
    void rotateSession(Long tenantId, Long userId, String oldSessionId, String newSessionId);
    /**
     * 关闭用户全部会话的审计记录。
     * 按租户和用户限定范围，批量补齐仍在线记录的退出信息。
     */
    void closeUserSessions(Long tenantId, Long userId, String logoutReason);
}
