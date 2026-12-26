package org.pkaq.web.core.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 验证 Web 的 Jackson 自动装配及宿主配置边界。
 */
class JacksonConfigurationTest {
    /**
     * 核验自动装配的唯一映射器。
     * 验证新旧时间格式与大整数，保留宿主日期格式和严格的请求语法。
     */
    @Test
    void customizesBootMapperWithoutReplacingHostSettings() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
                .withUserConfiguration(JacksonConfiguration.class)
                .withPropertyValues("spring.jackson.date-format=yyyy/MM/dd", "spring.jackson.time-zone=UTC")
                .run(context -> {
                    assertEquals(1, context.getBeansOfType(ObjectMapper.class).size());
                    JsonMapper mapper = context.getBean(JsonMapper.class);
                    var time = LocalDateTime.of(2026, 12, 15, 8, 15, 0, 123000000);
                    String json = mapper.writeValueAsString(time);
                    assertEquals("\"2026-12-15 08:15:00\"", json);
                    assertEquals(time.withNano(0), mapper.readValue(json, LocalDateTime.class));
                    assertEquals(time, mapper.readValue("\"2026-12-15T08:15:00.123\"", LocalDateTime.class));
                    assertEquals("\"1970/01/01\"", mapper.writeValueAsString(new Date(0)));
                    assertEquals("\"9223372036854775807\"", mapper.writeValueAsString(Long.MAX_VALUE));
                    assertThrows(JacksonException.class, () -> mapper.readTree("{'id':1}"));
                });
    }
}
