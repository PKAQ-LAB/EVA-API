package org.pkaq.core.auth.session;

/**
 * 会话存储的条件更新结果，仅创建或真正轮换时携带需发给客户端的新凭据。
 * @author PKAQ
 */
public record SessionDecision(String status, SessionRecord session, SessionKey issued) {
    /** 失效或并发轮换失败的请求不能建立身份。 */
    public boolean valid() {
        return session != null;
    }
}
