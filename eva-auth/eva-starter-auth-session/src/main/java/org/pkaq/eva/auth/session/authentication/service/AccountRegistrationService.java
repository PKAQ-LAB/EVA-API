package org.pkaq.eva.auth.session.authentication.service;

import org.pkaq.eva.auth.authentication.service.AbstractRegistrationService;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.config.RegistrationPolicy;
import org.pkaq.eva.auth.spi.IAccountRegistration;
import org.springframework.stereotype.Service;

/**
 * 根据设备会话配置控制独立模式注册。
 * 注册参数校验和账号写入由公共服务处理。
 */
@Service
public class AccountRegistrationService extends AbstractRegistrationService {
    // 应用认证与租户配置
    private final AuthConfig evaConfig;

    /**
     * 装配注册依赖。
     * 绑定当前协议的配置及公共账号创建入口。
     */
    public AccountRegistrationService(AuthConfig evaConfig, IAccountRegistration registration) {
        super(registration);
        this.evaConfig = evaConfig;
    }

    /**
     * 判定是否开放注册。
     * 沿用本协议的独立模式与认证启用条件。
     */
    @Override
    protected boolean isEnabled() {
        return RegistrationPolicy.isEnabled(evaConfig);
    }
}
