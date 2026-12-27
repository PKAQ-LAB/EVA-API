package org.pkaq.autoconfigure;

import org.pkaq.config.ValidatorConfiguration;
import org.pkaq.core.advice.JsonFilterAdvice;
import org.pkaq.core.i18n.I18NHelper;
import org.pkaq.core.properties.CoreProperties;
import org.pkaq.core.util.SpringUtils;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * 注册基础配置、消息解析与校验。
 * 由 eva-core 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@Import({
        CoreProperties.class, I18NHelper.class, JsonFilterAdvice.class, SpringUtils.class,
        ValidatorConfiguration.class
})
public class EvaCoreAutoConfiguration {
}
