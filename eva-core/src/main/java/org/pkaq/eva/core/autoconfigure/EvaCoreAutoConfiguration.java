package org.pkaq.eva.core.autoconfigure;

import org.pkaq.eva.core.advice.JsonFilterAdvice;
import org.pkaq.eva.core.config.ValidatorConfiguration;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.core.properties.CoreProperties;
import org.pkaq.eva.core.util.SpringUtils;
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
