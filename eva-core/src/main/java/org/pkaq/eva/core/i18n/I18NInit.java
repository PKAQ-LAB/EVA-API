package org.pkaq.eva.core.i18n;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Properties;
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
import org.springframework.core.io.support.ResourcePatternUtils;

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
        // 汇总类路径中各组件声明的消息资源，未引入的组件无需单独配置。
        Properties modules = PropertiesLoaderUtils.loadAllProperties(MODULE_BUNDLES, loader.getClassLoader());

        // 保留宿主配置顺序并去重，使应用的同名文案优先于组件。
        var basenames = new LinkedHashSet<>(properties.getBasename());

        // Boot 默认的 messages 在纯框架宿主中可能不存在，避免每次查询反复告警。
        if (basenames.contains("messages") && !loader.getResource("classpath:messages.properties").exists()
                && ResourcePatternUtils.getResourcePatternResolver(loader)
                .getResources("classpath*:messages_*.properties").length == 0) {
            basenames.remove("messages");
        }

        // 按模块名固定查找顺序，避免同名文案随 JAR 加载顺序变化。
        modules.stringPropertyNames().stream().sorted().map(modules::getProperty).forEach(basenames::add);
        // 宿主和组件均未提供该文案时，再查找核心模块的通用文案。
        basenames.add("i18n/core");

        // 沿用宿主的编码、系统语言回退策略和缺失文案处理方式。
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(basenames.toArray(String[]::new));
        source.setDefaultEncoding(properties.getEncoding().name());
        source.setFallbackToSystemLocale(properties.isFallbackToSystemLocale());
        source.setUseCodeAsDefaultMessage(properties.isUseCodeAsDefaultMessage());
        return source;
    }
}
