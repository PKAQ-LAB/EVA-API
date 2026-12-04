package org.pkaq.core.auth.config;

import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.properties.Jwt;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.charset.StandardCharsets;

/** JWT 配置以及启用该协议时的启动校验。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({Jwt.class, JwtAccessProperties.class})
public class JwtConfiguration {
    @Bean
    SmartInitializingSingleton jwtConfigurationValidation(EvaConfig config, JwtAccessProperties access, Jwt jwt) {
        return () -> {
            if (!access.active(config.getAuth())) {
                if (config.getAuth().isAuthenticationEnabled() && !config.getAuth().isOpenApiEnabled()) {
                    throw new IllegalStateException("开启认证时必须启用 JWT 或 OpenAPI 认证机制");
                }
                return;
            }
            if (jwt.getSecret() == null || jwt.getSecret().isBlank()
                    || jwt.getSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
                throw new IllegalStateException("eva.jwt.secret 必须提供且不得短于 32 字节");
            }
            if (jwt.getAlphaTtl() < 1000 || jwt.getBravoTtl() <= jwt.getAlphaTtl()) {
                throw new IllegalStateException("JWT 访问期限至少一秒，且必须小于刷新期限");
            }
        };
    }
}
