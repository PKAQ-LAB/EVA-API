package org.pkaq.core.i18n;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.SearchStrategy;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.context.MessageSourceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Properties;

/**
 * 汇总宿主和已引入组件的国际化资源，使用 Core 通用文案兜底。
 */
@AutoConfiguration(before = MessageSourceAutoConfiguration.class)
@EnableConfigurationProperties(MessageSourceProperties.class)
public class I18NInit {
    // 每个组件仅声明自己的模块名与消息资源路径
    private static final String MODULE_BUNDLES = "META-INF/eva/message-bundles.properties";

    /**
     * 装配应用统一的消息源。
     * 优先解析宿主配置，再按模块名依次查找组件资源，最后回退到通用文案。
     */
    @Bean
    @ConditionalOnMissingBean(name = "messageSource", search = SearchStrategy.CURRENT)
    public ResourceBundleMessageSource messageSource(MessageSourceProperties properties, ResourceLoader loader)
            throws IOException {
        Properties modules = PropertiesLoaderUtils.loadAllProperties(MODULE_BUNDLES, loader.getClassLoader());
        var basenames = new LinkedHashSet<>(properties.getBasename());
        modules.stringPropertyNames().stream().sorted().map(modules::getProperty).forEach(basenames::add);
        basenames.add("i18n/core");

        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(basenames.toArray(String[]::new));
        source.setDefaultEncoding(properties.getEncoding().name());
        source.setFallbackToSystemLocale(properties.isFallbackToSystemLocale());
        source.setUseCodeAsDefaultMessage(properties.isUseCodeAsDefaultMessage());
        return source;
    }
}
