package org.pkaq.eva.access.properties;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证无认证模块的后台任务可独立装配访问策略。
 */
class AccessAutoConfigurationTest {
    // 通过自动配置清单启动，覆盖未扫描 EVA 包的宿主
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Worker.class);

    /**
     * 验证租户和放行路径的绑定。
     * 仅使用基础模块及共享身份模块，避免任务依赖登录组件。
     */
    @Test
    void bindsAccessWithoutLogin() {
        runner.withPropertyValues("eva.mode=saas", "eva.tenant.enable=true", "eva.auth.permit[0]=/info")
                .run(context -> {
                    assertThat(context).hasSingleBean(EvaConfig.class);
                    EvaConfig config = context.getBean(EvaConfig.class);
                    assertThat(config.isSaasMode()).isTrue();
                    assertThat(config.getTenant().isEnable()).isTrue();
                    assertThat(config.getAuth().getPermit()).containsExactly("/info");
                });
    }

    /**
     * 验证匿名任务不能启用租户隔离。
     * 认证开关与租户配置冲突时应阻止应用启动。
     */
    @Test
    void rejectsAnonymousTenant() {
        runner.withPropertyValues("eva.auth.authentication.enabled=false", "eva.tenant.enable=true")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasMessage("eva.tenant.enable 开启时必须开启认证"));
    }

    /**
     * 验证宿主自定义访问配置仍受启动校验约束。
     * 禁用身份认证后，不能通过自定义配置绕过资源权限的前置条件。
     */
    @Test
    void validatesCustomAccessConfig() {
        EvaConfig custom = new EvaConfig();
        custom.getAuth().getAuthentication().setEnabled(false);
        custom.getResourcePermission().setEnable(true);
        runner.withBean(EvaConfig.class, () -> custom)
                .run(context -> assertThat(context.getStartupFailure())
                        .hasMessage("eva.resource-permission.enable 开启时必须开启认证"));
    }

    /**
     * 模拟只使用 Spring Boot 自动配置的后台任务。
     */
    @EnableAutoConfiguration
    static class Worker {
    }
}
