package org.pkaq.eva.web.config;

import org.pkaq.eva.core.util.json.JacksonObjectMapper;
import org.pkaq.eva.core.util.json.JavaTimeModule;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Web JSON 序列化配置。
 *
 * @author PKAQ
 */
@Configuration
public class JacksonConfiguration {

    /**
     * 定制 Spring Boot 自动配置的 Web 映射器。
     * 共享本地日期时间和长整数规则，保留宿主的时区及请求解析策略。
     */
    @Bean
    public JsonMapperBuilderCustomizer jsonMapperBuilderCustomizer() {
        return builder -> builder.addModules(new JavaTimeModule(), JacksonObjectMapper.longToStringModule());
    }
}
