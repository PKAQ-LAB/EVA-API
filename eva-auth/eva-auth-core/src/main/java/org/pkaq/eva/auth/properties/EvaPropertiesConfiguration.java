package org.pkaq.eva.auth.properties;

import org.pkaq.eva.access.properties.EvaConfigurationValidator;
import org.pkaq.eva.access.properties.IEvaConfigProvider;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * EVA 配置绑定适配器。
 *
 * <p>业务配置模型保持为普通 Java 对象，Spring 仅在该适配器中负责外部配置绑定。</p>
 *
 * @author PKAQ
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties
@Import(EvaConfigurationValidator.class)
public class EvaPropertiesConfiguration implements IEvaConfigProvider {

    /**
     * 将 eva 命名空间绑定为业务配置门面。
     * 使用当前配置创建 AuthConfig 实例。
     *
     * @return EVA 业务配置
     */
    @Override
    @Bean
    @ConfigurationProperties(prefix = "eva")
    public AuthConfig evaConfig() {
        return new AuthConfig();
    }
}
