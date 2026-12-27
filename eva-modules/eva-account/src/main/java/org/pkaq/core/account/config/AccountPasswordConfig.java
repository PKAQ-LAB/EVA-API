package org.pkaq.core.account.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Fallback;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 为账号创建、改密和登录校验提供统一的密码编码器。
 * 未装配认证协议的账号模块也能独立写入兼容的摘要。
 */
@Configuration(proxyBeanMethods = false)
public class AccountPasswordConfig {
    /**
     * 提供现有无前缀密码摘要的编码策略。
     * 宿主有专用的 BCrypt 配置时优先使用宿主提供的实例。
     */
    @Bean
    @Fallback
    @ConditionalOnMissingBean(BCryptPasswordEncoder.class)
    public BCryptPasswordEncoder bCryptPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
