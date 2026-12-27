package org.pkaq.autoconfigure;

import org.pkaq.config.OpenApiGlobalHeader;
import org.pkaq.core.advice.CommonResponseAdvice;
import org.pkaq.core.advice.ExceptionAdvice;
import org.pkaq.core.i18n.I18NConfig;
import org.pkaq.core.properties.EvaWebProperties;
import org.pkaq.web.core.advice.NoRepeatSubmitAdvice;
import org.pkaq.web.core.advice.WebLogAdvice;
import org.pkaq.web.core.client.ClientInfoResolver;
import org.pkaq.web.core.config.JacksonConfiguration;
import org.pkaq.web.core.exception.ErrorLogEnricher;
import org.pkaq.web.core.exception.HttpExceptionAdvice;
import org.pkaq.web.core.filter.CachedBodyFilter;
import org.pkaq.web.core.filter.RequestFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * 注册请求过滤、统一响应与 MVC 配置。
 * 由 eva-web 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
        ClientInfoResolver.class, CommonResponseAdvice.class, ErrorLogEnricher.class, EvaWebProperties.class,
        ExceptionAdvice.class, HttpExceptionAdvice.class, I18NConfig.class, JacksonConfiguration.class,
        NoRepeatSubmitAdvice.class, OpenApiGlobalHeader.class, RequestFilter.class, WebLogAdvice.class
})
public class EvaWebAutoConfiguration {
    /**
     * 提供请求体缓存过滤器。
     * 宿主已注册定制过滤器时沿用其实现，避免重复包装请求。
     */
    @Bean
    @ConditionalOnMissingBean(CachedBodyFilter.class)
    public CachedBodyFilter cachedBodyFilter() {
        return new CachedBodyFilter();
    }
}
