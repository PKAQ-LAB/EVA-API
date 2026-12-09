package org.pkaq.core.auth.config;

import org.springframework.context.annotation.Bean;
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
public class PasswordEncoderBean {
    /**
     * 构建密码摘要编码器。
     * 使用 BCrypt 完成密码散列和匹配。
     */
    @Bean
    public BCryptPasswordEncoder bCryptPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 提供认证所需的密码编码器。
     * 统一账号创建与登录校验采用的密码处理方式。
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        DelegatingPasswordEncoder encoder =
                (DelegatingPasswordEncoder) PasswordEncoderFactories.createDelegatingPasswordEncoder();
        encoder.setDefaultPasswordEncoderForMatches(bCryptPasswordEncoder());
        return encoder;
    }
}
