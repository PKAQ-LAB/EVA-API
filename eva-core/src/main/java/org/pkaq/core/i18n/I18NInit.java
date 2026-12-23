package org.pkaq.core.i18n;


import org.springframework.boot.autoconfigure.context.MessageSourceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.ArrayList;
import java.util.List;

/**
 * i18n配置项，内置SYSI18N为系统默认的内置国际化文件
 *
 * @author PKAQ
 */
@Configuration
@EnableConfigurationProperties(MessageSourceProperties.class)
public class I18NInit {
    /**
     * 消息来源。
     * 按配置的资源位置加载对应语言的消息。
     */
    @Bean
    public MessageSource messageSource(MessageSourceProperties messageSourceProperties) {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setDefaultEncoding(messageSourceProperties.getEncoding().name());

        // 复制宿主配置，避免修改与自动配置共享的消息资源列表。
        List<String> baseNames = new ArrayList<>(messageSourceProperties.getBasename());

        // 应用文案优先，内置消息作为回退。
        baseNames.add("i18n/SYSI18N");

        // 设置更新后的 basename 列表
        messageSource.setBasenames(baseNames.toArray(new String[0]));
        messageSource.setUseCodeAsDefaultMessage(messageSourceProperties.isUseCodeAsDefaultMessage());
        return messageSource;
    }

}
