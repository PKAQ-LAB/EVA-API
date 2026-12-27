package org.pkaq.eva.web.i18n;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.i18n.LocaleChangeInterceptor;

/**
 * 配置应用的多语言消息解析和区域语言选择。
 */
@Configuration
public class I18NConfig implements WebMvcConfigurer {

    /**
     * 语言环境变更拦截器。
     * 注册切换请求语言所需的拦截逻辑。
     */
    @Bean
    public LocaleChangeInterceptor localeChangeInterceptor() {
        LocaleChangeInterceptor interceptor = new LocaleChangeInterceptor();
        interceptor.setParamName("lang");
        return interceptor;
    }

    /**
     * 添加拦截器。
     * 将当前配置的拦截器加入 MVC 请求链。
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(localeChangeInterceptor());
    }
}
