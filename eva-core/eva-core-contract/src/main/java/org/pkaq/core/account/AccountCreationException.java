package org.pkaq.core.account;

/**
 * 账号创建失败原因，调用模块负责转换其业务错误码。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public class AccountCreationException extends RuntimeException {
    // 创建账号失败的原因
    private final Reason reason;

    /**
     * 按明确失败原因构造异常。
     * 通过构造参数设置reason，供实例后续使用。
     */
    public AccountCreationException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    /**
     * 获取失败原因。
     * 直接返回账号创建异常中保存的 reason 值。
     */
    public Reason getReason() {
        return reason;
    }

    /**
     * 账号创建失败分类。
     */
    public enum Reason {
        INVALID_ACCOUNT,
        MISSING_PASSWORD,
        DUPLICATE_ACCOUNT
    }
}
