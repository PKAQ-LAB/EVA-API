package org.pkaq.eva.auth.session.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.pkaq.eva.auth.properties.EvaPropertiesConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;

class SessionConfigurationValidatorTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(EvaPropertiesConfiguration.class, SessionConfigurationValidator.class);

    /**
     * 验证轮换间隔为零时启动失败。
     */
    @Test
    void shouldRejectZeroRotationInterval() {
        contextRunner.withPropertyValues("eva.auth.session.rotation-interval=0s").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasMessage("会话期限必须满足 0 < 轮换间隔 < 空闲期限 <= 绝对期限");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"500ms", "1500ms", "2147483648s"})
    void rejectsIdleTimeoutsThatSpringSessionCannotRepresent(String idle) {
        contextRunner.withPropertyValues("eva.auth.session.rotation-interval=100ms",
                "eva.auth.session.idle-timeout=" + idle, "eva.auth.session.absolute-timeout=25000d")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasMessage("会话空闲期限必须是 1 到 2147483647 之间的整秒数");
                });
    }

    /** 验证认证开启时不能关闭全部现有认证机制。 */
    @Test
    void shouldRejectAuthenticationWithoutMechanism() {
        contextRunner.withPropertyValues("eva.auth.session.enabled=false", "eva.auth.open-api.enabled=false")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasMessage("开启认证时必须启用设备会话或 OpenAPI 认证机制");
                });
    }
}
