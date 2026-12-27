package org.pkaq.core.auth.config;

import org.junit.jupiter.api.Test;
import org.pkaq.core.account.config.AccountPasswordConfig;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证宿主密码配置与账号、登录模块的装配顺序。
 */
class PasswordEncoderBeanTest {
    /**
     * 核对缺省和宿主覆盖场景。
     * 两种配置顺序均应优先注入宿主提供的编码器。
     */
    @Test
    void respectsHostEncoder() {
        verify(AccountPasswordConfig.class, PasswordEncoderBean.class);
        verify(Host.class, AccountPasswordConfig.class, PasswordEncoderBean.class);
        verify(AccountPasswordConfig.class, PasswordEncoderBean.class, Host.class);
    }

    /**
     * 校验新写入的无前缀摘要。
     * 正确凭据应匹配，错误凭据应被拒绝。
     */
    private void verify(Class<?>... configs) {
        try (var context = new AnnotationConfigApplicationContext(configs)) {
            BCryptPasswordEncoder account = context.getBean(BCryptPasswordEncoder.class);
            PasswordEncoder login = context.getBean(PasswordEncoder.class);
            String hash = account.encode("sample");

            // 宿主配置存在时不使用框架的后备实例。
            if (context.containsBean("hostEncoder")) {
                assertSame(context.getBean("hostEncoder"), account);
            }
            assertTrue(login.matches("sample", hash));
            assertFalse(login.matches("different", hash));
        }
    }

    /**
     * 模拟宿主提供独立的密码强度配置。
     */
    @Configuration(proxyBeanMethods = false)
    static class Host {
        /**
         * 提供测试账号专用的编码器。
         * 较低的工作因子仅用于隔离测试。
         */
        @Bean
        BCryptPasswordEncoder hostEncoder() {
            return new BCryptPasswordEncoder(5);
        }
    }
}
