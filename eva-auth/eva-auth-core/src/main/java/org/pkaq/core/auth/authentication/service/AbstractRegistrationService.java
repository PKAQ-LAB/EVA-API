package org.pkaq.core.auth.authentication.service;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.account.AccountCreationException;
import org.pkaq.core.auth.AuthCodes;
import org.pkaq.core.auth.authentication.bo.RegistrationBo;
import org.pkaq.core.auth.spi.IAccountRegistration;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;

/**
 * 统一校验自助注册的输入并创建普通账号。
 * 具体协议控制注册开关，账号写入与错误响应共用同一流程。
 */
@RequiredArgsConstructor
public abstract class AbstractRegistrationService {
    // 普通账号创建入口
    private final IAccountRegistration registration;

    /**
     * 核实当前协议是否开放注册。
     * 由协议模块结合部署模式和认证开关判断。
     */
    protected abstract boolean isEnabled();

    /**
     * 注册账号并返回字符串编号。
     * 先判断注册开关，再校验凭据和昵称，不创建登录会话。
     */
    public String register(RegistrationBo request) {
        // 未开放注册时不处理账号或凭据。
        if (!isEnabled()) {
            AuthCodes.REGISTRATION_DISABLED.newException();
        }

        // 校验注册账号是否符合允许的格式
        if (null == request || null == request.getAccount()
                || !request.getAccount().matches("[A-Za-z0-9][A-Za-z0-9_.-]{2,63}")) {
            AuthCodes.REGISTRATION_INVALID_ACCOUNT.newException();
        }
        String password = request.getPassword();

        // 按字符数量和内容规则校验注册密码
        if (null == password || password.codePointCount(0, password.length()) < 8 || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72
                || password.chars().anyMatch(Character::isISOControl)) {
            AuthCodes.REGISTRATION_INVALID_PASSWORD.newException();
        }
        String nickName = request.getNickName();

        // 拒绝超长或包含控制字符的昵称
        if (null != nickName && (nickName.length() > 64 || nickName.chars().anyMatch(Character::isISOControl))) {
            AuthCodes.REGISTRATION_INVALID_NICKNAME.newException();
        }
        // 兼容现有前端MD5登录契约，MD5不构成安全增强，持久化仍由共享入口单次BCrypt。
        String loginPassword = DigestUtils.md5DigestAsHex(password.getBytes(StandardCharsets.UTF_8));
        try {
            Long accountId = registration.create(request.getAccount(), loginPassword, nickName);

            // 注册未取得有效账号编号时中止并回滚
            if (null == accountId || accountId <= 0L) {
                throw new IllegalStateException("账号创建未返回有效编号");
            }
            return accountId.toString();
        } catch (AccountCreationException exception) {
            // 按账号写入失败原因转换为注册错误
            switch (exception.getReason()) {
                case INVALID_ACCOUNT -> AuthCodes.REGISTRATION_INVALID_ACCOUNT.newException();
                case MISSING_PASSWORD -> AuthCodes.REGISTRATION_INVALID_PASSWORD.newException();
                case DUPLICATE_ACCOUNT -> AuthCodes.REGISTRATION_DUPLICATE_ACCOUNT.newException();
            }
            throw new IllegalStateException("账号创建失败");
        }
    }
}
