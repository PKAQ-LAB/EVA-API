package org.pkaq.eva.booter.auth.session;

import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.properties.EvaPropertiesConfiguration;
import org.pkaq.eva.file.UploadProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * EVA 独立配置文件加载测试。
 *
 * @author PKAQ
 */
class EvaConfigDataIntegrationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(EvaPropertiesConfiguration.class, UploadProperties.class)
            .withPropertyValues("spring.config.import=classpath:config/eva/eva.yaml");

    /**
     * 验证开发环境加载公共配置和开发覆盖配置。
     */
    @Test
    void shouldLoadDevelopmentEvaConfiguration() {
        contextRunner.withPropertyValues(
                        "spring.profiles.active=dev",
                        "EVA_MINIO_URL=http://test-minio")
                .run(context -> {
                    AuthConfig config = context.getBean(AuthConfig.class);

                    assertThat(config.isStandaloneMode()).isTrue();
                    assertThat(config.getAuth().getSession().getRotationInterval()).isEqualTo(java.time.Duration.ofMinutes(10));
                    assertThat(context.getBean(UploadProperties.class).getType()).isEqualTo("ng");
                    assertThat(context.getBean(UploadProperties.class).getMinIo().getUrl()).isEqualTo("http://test-minio");
                    assertThat(config.getCookie().isSecure()).isFalse();
                    assertThat(config.getAuth().isOpenApiEnabled()).isTrue();
                    assertThat(config.getAuth().matchOpenApiPath("/apr/example")).isTrue();
                    assertThat(config.getDataPermission().isEnable()).isTrue();
                });
    }

    /**
     * 验证生产环境加载安全 Cookie 及设备会话期限。
     */
    @Test
    void shouldLoadProductionEvaConfiguration() {
        contextRunner.withPropertyValues(
                        "spring.profiles.active=prod")
                .run(context -> {
                    AuthConfig config = context.getBean(AuthConfig.class);

                    assertThat(config.getAuth().getSession().getIdleTimeout()).isEqualTo(java.time.Duration.ofDays(7));
                    assertThat(config.getCookie().isSecure()).isTrue();
                    assertThat(config.getAuth().getSession().getAbsoluteTimeout()).isEqualTo(java.time.Duration.ofDays(30));
                    assertThat(context.getBean(UploadProperties.class).getStoragePath()).isEqualTo("E://evapic/storage");
                });
    }
}
