package org.pkaq.eva.auth.jwt.config;

import java.nio.charset.StandardCharsets;
import org.pkaq.eva.auth.jwt.properties.Jwt;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * JWT 配置以及启用该协议时的启动校验。
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({Jwt.class, JwtAccessProperties.class})
public class JwtConfiguration {
    /**
     * 在启动阶段验证令牌配置。
     * 核对认证模块选择与签名配置，及早暴露不一致设置。
     */
    @Bean
    SmartInitializingSingleton jwtConfigurationValidation(AuthConfig config, JwtAccessProperties access, Jwt jwt) {
        return () -> {
            // 未激活令牌认证时校验是否存在可用的其他认证方式
            if (!access.active(config.getAuth())) {
                // 启用认证却没有可用认证通道时阻止启动
                if (config.getAuth().isAuthenticationEnabled() && !config.getAuth().isOpenApiEnabled()) {
                    throw new IllegalStateException("开启认证时必须启用 JWT 或 OpenAPI 认证机制");
                }
                return;
            }

            // 签名密钥缺失或强度不足时拒绝启动
            if (jwt.getSecret() == null || jwt.getSecret().isBlank()
                    || jwt.getSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
                throw new IllegalStateException("eva.jwt.secret 必须提供且不得短于 32 字节");
            }

            // 确保访问令牌有效期合理且短于刷新令牌
            if (jwt.getAlphaTtl() < 1000 || jwt.getBravoTtl() <= jwt.getAlphaTtl()) {
                throw new IllegalStateException("JWT 访问期限至少一秒，且必须小于刷新期限");
            }
        };
    }
}
