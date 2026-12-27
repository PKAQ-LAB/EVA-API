package org.pkaq.core.auth.config;

import org.pkaq.core.account.config.AccountPasswordConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 为密码保存和登录校验提供一致的编码策略。
 * @author PKAQ
 */
@Component
@Import(AccountPasswordConfig.class)
public class PasswordEncoderBean {
    /**
     * 提供认证所需的密码编码器。
     * 统一账号创建与登录校验采用的密码处理方式。
     */
    @Bean
    @Primary
    public PasswordEncoder passwordEncoder(BCryptPasswordEncoder accountEncoder) {
        DelegatingPasswordEncoder encoder =
                (DelegatingPasswordEncoder) PasswordEncoderFactories.createDelegatingPasswordEncoder();
        encoder.setDefaultPasswordEncoderForMatches(accountEncoder);
        return encoder;
    }
}
