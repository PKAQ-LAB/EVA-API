package org.pkaq.eva.account;

import java.nio.charset.StandardCharsets;
import org.pkaq.eva.core.codes.CommonCodes;

/**
 * 不依赖系统管理模块的统一账号创建契约。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public interface IAccountCreation {
    /**
     * 校验提交给 BCrypt 的密码长度。
     * 在头像转正或创建租户前按 UTF-8 字节计数，是否必填由业务入口决定。
     */
    static void validatePasswordLength(String password) {
        // BCrypt 编码器最多接受 72 字节，超限直接返回参数长度错误。
        if (null != password && password.getBytes(StandardCharsets.UTF_8).length > 72) {
            CommonCodes.PARAM_LENGTH.newException();
        }
    }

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
