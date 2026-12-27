package org.pkaq.eva.booter.core.properties;

import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.autoconfigure.AccessAutoConfiguration;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.properties.EvaPropertiesConfiguration;
import org.pkaq.eva.file.UploadProperties;
import org.pkaq.eva.web.properties.EvaWebProperties;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * EVA 配置绑定测试。
 *
 * @author PKAQ
 */
class EvaPropertiesConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AccessAutoConfiguration.class))
            .withUserConfiguration(EvaPropertiesConfiguration.class, UploadProperties.class);

    /**
     * 验证 EVA 配置通过独立适配器完成绑定。
     */
    @Test
    void shouldBindEvaConfigurationThroughAdapter() {
        contextRunner.withPropertyValues(
                        "eva.mode=platform",
                        "eva.tenant.enable=true",
                        "eva.tenant.mode=schema",
                        "eva.tenant.prefix=customer_",
                        "eva.auth.authentication.load-roles=true",
                        "eva.auth.session.rotation-interval=12m",
                        "eva.upload.type=ng")
                .run(context -> {
                    assertThat(context).hasSingleBean(EvaConfig.class).hasSingleBean(AuthConfig.class);

                    AuthConfig config = context.getBean(AuthConfig.class);
                    assertThat(config.isPlatformMode()).isTrue();
                    assertThat(config.getAuth().getAuthentication().isLoadRoles()).isTrue();
                    assertThat(config.getTenant().isSchemaMode()).isTrue();
                    assertThat(config.getTenant().getPrefix()).isEqualTo("customer_");
                    assertThat(config.getAuth().getSession().getRotationInterval()).isEqualTo(java.time.Duration.ofMinutes(12));
                    assertThat(context.getBean(UploadProperties.class).getType()).isEqualTo("ng");
                });
    }

    /**
     * 验证业务配置模型可以脱离 Spring 独立使用。
     */
    @Test
    void shouldCreateEvaConfigurationWithoutSpring() {
        AuthConfig config = new AuthConfig();

        assertThat(config.isStandaloneMode()).isTrue();
        assertThat(config.getAuth().getAuthentication().isLoadRoles()).isFalse();
        assertThat(config.getTenant()).isNotNull();
        assertThat(config.getAuth().getSession().getAbsoluteTimeout()).isEqualTo(java.time.Duration.ofDays(30));
        assertThat(new UploadProperties().getMinIo()).isNull();
    }

    /** 验证显式关闭认证时同时关闭会话入口。 */
    @Test
    void shouldAllowExplicitAnonymousApplication() {
        contextRunner.withPropertyValues("eva.auth.authentication.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    AuthConfig config = context.getBean(AuthConfig.class);
                    assertThat(config.getAuth().isAuthenticationEnabled()).isFalse();
                    assertThat(config.getAuth().isSessionEnabled()).isFalse();
                    assertThat(config.getAuth().isOpenApiEnabled()).isFalse();
                });
    }

    /** 验证资源权限不能在关闭认证的情况下启用。 */
    @Test
    void shouldRejectResourcePermissionWithoutAuthentication() {
        assertInvalidCapability("eva.resource-permission.enable=true",
                "eva.resource-permission.enable 开启时必须开启认证");
    }

    /** 验证数据权限不能在关闭认证的情况下启用。 */
    @Test
    void shouldRejectDataPermissionWithoutAuthentication() {
        assertInvalidCapability("eva.data-permission.enable=true",
                "eva.data-permission.enable 开启时必须开启认证");
    }

    /** 验证匿名请求不能启用需要可信身份的租户路由。 */
    @Test
    void shouldRejectTenantRoutingWithoutAuthentication() {
        assertInvalidCapability("eva.tenant.enable=true",
                "eva.tenant.enable 开启时必须开启认证");
    }

    /** 验证数据权限可以独立于接口资源权限启用。 */
    @Test
    void shouldAllowDataPermissionWithoutResourcePermission() {
        contextRunner.withPropertyValues(
                        "eva.resource-permission.enable=false",
                        "eva.data-permission.enable=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    AuthConfig config = context.getBean(AuthConfig.class);
                    assertThat(config.getDataPermission().isEnable()).isTrue();
                    assertThat(config.getResourcePermission().isEnable()).isFalse();
                });
    }

    /**
     * 验证宿主显式扫描配置包的场景。
     * 重复启用自动配置时仍然只能提供一份包含认证细节的访问策略。
     */
    @Test
    void scansAuthAndAccessTogether() {
        new ApplicationContextRunner()
                .withUserConfiguration(ScanHost.class)
                .withConfiguration(AutoConfigurations.of(AccessAutoConfiguration.class))
                .withPropertyValues("eva.auth.session.idle-timeout=30m", "eva.norepeat-ttl=2s")
                .run(context -> {
                    assertThat(context).hasSingleBean(EvaConfig.class).hasSingleBean(AuthConfig.class);
                    assertThat(context.getBean(AuthConfig.class).getAuth().getSession().getIdleTimeout())
                            .isEqualTo(java.time.Duration.ofMinutes(30));
                    assertThat(context.getBean(EvaWebProperties.class).getNorepeatTtl())
                            .isEqualTo(java.time.Duration.ofSeconds(2));
                });
    }

    /**
     * 验证共享访问组件先被扫描时的注册顺序。
     * 认证配置存在时必须始终只装配包含完整认证能力的一份配置。
     */
    @Test
    void accessBeforeAuthUsesOneConfig() {
        new ApplicationContextRunner()
                .withUserConfiguration(AccessAutoConfiguration.class, EvaPropertiesConfiguration.class)
                .run(context -> assertThat(context).hasSingleBean(EvaConfig.class).hasSingleBean(AuthConfig.class));
    }

    /**
     * 模拟宿主程序的组件扫描入口。
     */
    @ComponentScan(basePackageClasses = {EvaPropertiesConfiguration.class, EvaConfig.class, EvaWebProperties.class})
    static class ScanHost {
    }

    /**
     * 检查匿名配置的启动限制。
     * 逐项校验依赖可信身份的开关与对应的错误提示。
     */
    private void assertInvalidCapability(String property, String expectedMessage) {
        contextRunner.withPropertyValues("eva.auth.authentication.enabled=false", property)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasMessage(expectedMessage);
                });
    }
}
