package org.pkaq.eva.core.i18n;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.context.MessageSourceProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.context.support.StaticMessageSource;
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
                                .isEqualTo("请先选择一条记录");
                    });
        }
    }

    /**
     * 验证独立任务无需显式配置资源文件。
     * 仅引入 Core 时自动装配通用文案，认证、权限、审计及系统管理资源均不可见。
     */
    @Test
    void loadsOnlyCoreMessages() {
        new ApplicationContextRunner().withUserConfiguration(Worker.class).run(context -> {
            assertThat(context).hasSingleBean(ResourceBundleMessageSource.class);
            assertThat(context.getBean(ResourceBundleMessageSource.class).getBasenameSet())
                    .doesNotContain("messages");
            assertThat(context.getMessage("common.query_success", null, Locale.US)).isEqualTo("Query successful");
            assertThat(context.getMessage("common.code.required", null, Locale.CHINA)).isEqualTo("编码不允许为空");

            // 缺少对应组件时不得暴露该组件的业务文案
            for (String key : new String[]{"auth.registration_disabled", "limited_user", "sys.operate.description",
                    "sys.dict.code.empty"}) {
                assertThat(context.getMessage(key, null, null, Locale.CHINA)).isNull();
            }
        });
    }

    /**
     * 保留只配置英文资源的宿主消息。
     * 默认资源不存在时仍按请求语言查找同名的地区文件。
     */
    @Test
    void keepsLocaleOnlyMessages(@TempDir Path directory) throws IOException {
        Files.writeString(directory.resolve("messages_en.properties"), "common.save_success=Stored");
        try (var loader = new URLClassLoader(new URL[]{directory.toUri().toURL()}, getClass().getClassLoader())) {
            new ApplicationContextRunner().withClassLoader(loader).withUserConfiguration(Worker.class)
                    .run(context -> assertThat(context.getMessage("common.save_success", null, Locale.US))
                            .isEqualTo("Stored"));
        }
    }

    /**
     * 验证宿主可自行提供完整的消息源。
     * 已存在标准名称的消息源时，框架不替换或重复注册。
     */
    @Test
    void keepsHostMessageSource() {
        var custom = new StaticMessageSource();
        new ApplicationContextRunner().withUserConfiguration(Worker.class)
                .withBean("messageSource", StaticMessageSource.class, () -> custom)
                .run(context -> assertThat(context.getBean("messageSource")).isSameAs(custom));
    }

    /**
     * 模拟不扫描 EVA 包、仅使用自动配置的独立任务。
     */
    @EnableAutoConfiguration
    static class Worker {
    }
}
