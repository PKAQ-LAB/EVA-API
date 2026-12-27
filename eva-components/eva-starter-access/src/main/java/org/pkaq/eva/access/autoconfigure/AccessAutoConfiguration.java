package org.pkaq.eva.access.autoconfigure;

import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.properties.EvaConfigurationValidator;
import org.pkaq.eva.access.properties.IEvaConfigProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * 在宿主未提供身份配置时独立装配访问策略并校验配置。
 */
@AutoConfiguration
@EnableConfigurationProperties
@Import(EvaConfigurationValidator.class)
public class AccessAutoConfiguration {

    /**
     * 将 eva 命名空间绑定为业务配置门面。
     * 使用当前配置创建 EvaConfig 实例。
     *
     * @return EVA 业务配置
     */
    @Bean
    @ConfigurationProperties(prefix = "eva")
    @ConditionalOnMissingBean({EvaConfig.class, IEvaConfigProvider.class})
    public EvaConfig accessDefaults() {
        return new EvaConfig();
    }
}
