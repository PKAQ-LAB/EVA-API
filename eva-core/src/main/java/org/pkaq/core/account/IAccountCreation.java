package org.pkaq.core.account;

/**
 * 不依赖系统管理模块的统一账号创建契约。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public interface IAccountCreation {
    /**
     * 校验账号合法性，失败抛出账号创建异常。
     * 检查账号是否满足创建要求，失败时阻止继续创建。
     */
    void validateAccount(String account);

    /**
     * 创建认证账号。
     * 按账号创建指令建立身份，交由具体实现维护持久化状态。
     */
    Long create(AccountCreationCommand command);
}
