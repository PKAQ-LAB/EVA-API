package org.pkaq.core.auth.audit.consts;

/**
 * 登录流程共享的审计请求属性名称。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public final class LoginAuditConsts {

    public static final String LOGIN_ACCOUNT_ATTRIBUTE = "LOGIN_ACCOUNT";
    public static final String LOGIN_TENANT_ID_ATTRIBUTE = "LOGIN_TENANT_ID";

    /**
     * 限制审计常量类实例化。
     * 登录处理器与审计服务通过约定的请求属性传递身份。
     */
    private LoginAuditConsts() {
    }
}
