package org.pkaq.core.i18n;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.context.MessageSourceProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证宿主与框架共用的消息配置。
 * 同时装配 Spring Boot 和 EVA，检查应用文案优先并保留内置消息。
 */
class I18NInitTest {
    /**
     * 验证只绑定一次消息配置。
     * 宿主覆盖同名文案，未覆盖的键回退到 EVA 中文资源。
     */
    @Test
    void sharesMessageProperties(@TempDir Path directory) throws IOException {
        // 仅在本次测试的临时目录中模拟业务项目的消息文件。
        Files.writeString(directory.resolve("messages-test.properties"), "success=宿主成功");
        URL[] resources = {directory.toUri().toURL()};
        try (URLClassLoader loader = new URLClassLoader(resources, getClass().getClassLoader())) {
            new ApplicationContextRunner()
                    .withClassLoader(loader)
                    .withUserConfiguration(I18NInit.class)
                    .withConfiguration(AutoConfigurations.of(MessageSourceAutoConfiguration.class))
                    .withPropertyValues("spring.messages.basename=messages-test")
                    .run(context -> {
                        assertThat(context).hasSingleBean(MessageSourceProperties.class);
                        assertThat(context.getBean(MessageSourceProperties.class).getBasename())
                                .containsExactly("messages-test");
                        assertThat(context.getMessage("success", null, Locale.CHINA)).isEqualTo("宿主成功");
                        assertThat(context.getMessage("param_id_notnull", null, Locale.CHINA))
                                .isEqualTo("ID参数不允许为空");
                    });
        }
    }
}
