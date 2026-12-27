package org.pkaq.eva.log.config;

import org.junit.jupiter.api.Test;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.log.pointcut.BizLogAdvice;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证日志采集模块可独立绑定开关和装配切面。
 */
class BizLogPropertiesTest {
    // 只装配采集切面及必要依赖，不装配日志存储和核心配置门面
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(I18NHelper.class, BizLogProperties.class, BizLogAdvice.class);

    /**
     * 验证日志采集默认关闭。
     * 单独启用归档时不创建采集切面。
     */
    @Test
    void skipsCollectionByDefault() {
        runner.withPropertyValues("eva.bizlog.archive.enabled=true").run(context -> {
            assertThat(context).hasSingleBean(BizLogProperties.class).doesNotHaveBean(BizLogAdvice.class);
            assertThat(context.getBean(BizLogProperties.class).isEnabled()).isFalse();
        });
    }

    /**
     * 验证原采集开关可独立装配日志切面。
     * 不引入归档模块时仅依靠采集模块完成绑定。
     */
    @Test
    void enablesCollectionWithoutArchive() {
        runner.withPropertyValues("eva.bizlog.enabled=true", "eva.bizlog.archive.enabled=false").run(context -> {
            assertThat(context).hasSingleBean(BizLogProperties.class).hasSingleBean(BizLogAdvice.class);
            assertThat(context.getBean(BizLogProperties.class).isEnabled()).isTrue();
        });
    }
}
