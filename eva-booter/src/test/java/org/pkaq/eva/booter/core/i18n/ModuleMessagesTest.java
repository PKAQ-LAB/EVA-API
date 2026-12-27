package org.pkaq.eva.booter.core.i18n;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.core.config.ValidatorConfiguration;
import org.pkaq.eva.core.i18n.I18NInit;
import org.pkaq.eva.core.mvc.bo.IdCodeBo;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 Session 和 JWT 宿主在未列举模块资源时的消息加载及覆盖顺序。
 */
class ModuleMessagesTest {
    // 仅装配真实的消息源与校验器，不连接数据库或缓存
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ValidatorConfiguration.class)
            .withConfiguration(AutoConfigurations.of(I18NInit.class, MessageSourceAutoConfiguration.class));

    /**
     * 核对不同组件声明的消息。
     * 同时检查中英文、登录名占位符、日志分隔符及业务对象校验提示。
     */
    @Test
    void discoversModuleMessages() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(ResourceBundleMessageSource.class);
            assertThat(context.getMessage("common.save_success", null, Locale.US)).isEqualTo("Saved successfully");
            assertThat(context.getMessage(AuthCodes.REGISTRATION_DISABLED.getKey(), null, Locale.CHINA))
                    .isEqualTo("自助注册未开启");
            assertThat(context.getMessage(AuthCodes.REGISTRATION_DISABLED.getKey(), null, Locale.US))
                    .isEqualTo("Self-registration is disabled");
            assertThat(context.getMessage(AuthCodes.LOGIN_SUCCESS_WELCOME.getKey(), new Object[]{"张三"}, Locale.CHINA))
                    .isEqualTo("登录成功，欢迎回来 [张三]");
            assertThat(context.getMessage("limited_user", null, Locale.CHINA))
                    .isEqualTo("用户权限不足，请联系管理员。");
            assertThat(context.getMessage("sys.operate.description", null, Locale.CHINA)).isEqualTo("描述: ");
            assertThat(context.getMessage("sys.dict.code.empty", null, Locale.US))
                    .isEqualTo("dict code cannot be empty.");
            assertThat(context.getMessage("sys.dict.code.empty", null, Locale.CHINA)).isEqualTo("字典编码不能为空");
            var validator = context.getBean(LocalValidatorFactoryBean.class);
            assertThat(validator.validate(new IdCodeBo())).extracting(violation -> violation.getMessage())
                    .containsExactly("编码不允许为空");
        });
    }

    /**
     * 验证业务项目的自定义资源优先。
     * 保留旧配置中的资源路径时，宿主同名键覆盖组件，其余键继续按模块回退。
     */
    @Test
    void prefersHostMessages(@TempDir Path directory) throws IOException {
        Path folder = Files.createDirectories(directory.resolve("i18n"));
        Files.writeString(folder.resolve("i18n.properties"),
                "auth.registration_disabled=请联系管理员开通\nsys.dict.code.empty=缺少编码");
        URL[] resources = {directory.toUri().toURL()};
        try (URLClassLoader loader = new URLClassLoader(resources, getClass().getClassLoader())) {
            runner.withClassLoader(loader).withPropertyValues("spring.messages.basename=i18n/i18n,i18n/sys")
                    .run(context -> {
                        assertThat(context.getMessage("auth.registration_disabled", null, Locale.CHINA))
                                .isEqualTo("请联系管理员开通");
                        assertThat(context.getMessage("sys.dict.code.empty", null, Locale.CHINA)).isEqualTo("缺少编码");
                        assertThat(context.getMessage("auth.registration_duplicate_account", null, Locale.CHINA))
                                .isEqualTo("账号已存在");
                        assertThat(context.getMessage("common.save_success", null, Locale.CHINA)).isEqualTo("保存成功");
                        assertThat(context.getBean(ResourceBundleMessageSource.class).getBasenameSet())
                                .containsOnlyOnce("i18n/sys");
                    });
        }
    }
}
