package org.pkaq.eva.auth.session.model;

/**
 * 会话存储的条件更新结果，仅创建或真正轮换时携带需发给客户端的新凭据。
 * @author PKAQ
 */
public record SessionDecision(
        // 会话操作结果状态
        String status,
        // 本次校验或换发后的会话记录
        SessionRecord session,
        // 本次签发的新会话凭据
        SessionKey issued) {
    /**
     * 失效或并发轮换失败的请求不能建立身份。
     * 以是否取得可用会话记录作为判断依据。
     */
    public boolean valid() {
        return session != null;
    }
}
