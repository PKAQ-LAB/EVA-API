package org.pkaq.eva.license.config;

import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.license.LicenseCheckInterceptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 注册业务请求所需的拦截器和响应转换规则。
 * @author PKAQ
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "eva.license", name = "enable", havingValue = "true")
public class WebConfigurer implements WebMvcConfigurer {

    // 许可证校验拦截器
    private final LicenseCheckInterceptor licenseCheckInterceptor;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 配置license鉴权拦截器
     * 将当前配置的拦截器加入 MVC 请求链。
     *
     * @param registry
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(licenseCheckInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(evaConfig.getAuth().getPermit());
    }

    // 解决乱码问题 StringHttpMessageConverter默认编码为ISO-8859-1
    /**
     * 响应正文转换器。
     * 使用当前配置创建 StringHttpMessageConverter 实例。
     */
    @Bean
    public HttpMessageConverter<String> responseBodyConverter() {
        return new StringHttpMessageConverter(StandardCharsets.UTF_8);
    }
}

