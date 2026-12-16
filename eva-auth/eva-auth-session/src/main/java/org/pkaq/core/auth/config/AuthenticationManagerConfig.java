package org.pkaq.core.auth.config;

import lombok.AllArgsConstructor;
import org.pkaq.core.auth.authentication.provider.LoginAuthenticationProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.authentication.configuration.GlobalAuthenticationConfigurerAdapter;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 装配登录过程使用的身份认证管理器。
 * @author PKAQ
 */
@Configuration
@AllArgsConstructor
public class AuthenticationManagerConfig extends GlobalAuthenticationConfigurerAdapter {
    // 用户口令认证提供者
    private final LoginAuthenticationProvider loginAuthenticationProvider;

    // 登录身份加载服务
    private final UserDetailsService userDetailsService;

    // 口令编码与校验器
    private final PasswordEncoder passwordEncoder;

    /**
     * 创建认证管理器。
     * 组合应用配置的认证提供者，供登录过滤器使用。
     */
    @Override
    public void init(AuthenticationManagerBuilder auth) {
        auth.authenticationProvider(loginAuthenticationProvider)
                // 设置UserDetailsService
                .userDetailsService(userDetailsService)
                // 使用统一密码编码器
                .passwordEncoder(passwordEncoder);
    }

}
