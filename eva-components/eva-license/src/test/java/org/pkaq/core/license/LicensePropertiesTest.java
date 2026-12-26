package org.pkaq.core.license;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证许可证模块独立绑定开关和证书参数。
 */
class LicensePropertiesTest {
    // 只装配配置绑定器和许可证配置，不安装证书
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(LicenseProperties.class);

    /**
     * 核对原有许可证配置键。
     * 读取证书和公钥库参数，确认路径、密码与项目名分别绑定。
     */
    @Test
    void bindsLicenseSettings() {
        runner.withPropertyValues(
                        "eva.license.enable=true",
                        "eva.license.alias=test-alias",
                        "eva.license.keystore-pwd=test-password",
                        "eva.license.path=keys/test.store",
                        "eva.license.license=keys/test.lic",
                        "eva.license.subject=test-subject")
                .run(context -> {
                    assertThat(context).hasSingleBean(LicenseProperties.class);
                    LicenseProperties properties = context.getBean(LicenseProperties.class);
                    assertThat(properties.isEnable()).isTrue();
                    assertThat(properties.getAlias()).isEqualTo("test-alias");
                    assertThat(properties.getKeystorePwd()).isEqualTo("test-password");
                    assertThat(properties.getPath()).isEqualTo("keys/test.store");
                    assertThat(properties.getLicense()).isEqualTo("keys/test.lic");
                    assertThat(properties.getSubject()).isEqualTo("test-subject");
                    assertThat(properties.toString()).doesNotContain("test-password");
                });
    }

    /**
     * 核对缺省的许可证配置。
     * 未启用许可证时开关保持关闭，不填充任何密钥库或证书信息。
     */
    @Test
    void remainsDisabledByDefault() {
        runner.run(context -> {
            LicenseProperties properties = context.getBean(LicenseProperties.class);
            assertThat(properties.isEnable()).isFalse();
            assertThat(properties.getAlias()).isNull();
            assertThat(properties.getKeystorePwd()).isNull();
            assertThat(properties.getPath()).isNull();
            assertThat(properties.getLicense()).isNull();
            assertThat(properties.getSubject()).isNull();
        });
    }
}
