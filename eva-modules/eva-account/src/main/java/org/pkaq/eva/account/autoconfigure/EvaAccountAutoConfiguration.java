package org.pkaq.eva.account.autoconfigure;

import org.pkaq.eva.account.config.AccountPasswordConfig;
import org.pkaq.eva.account.service.AccountCreationService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * 注册账号创建与密码配置。
 * 由 eva-account 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@Import({
        AccountCreationService.class, AccountPasswordConfig.class
})
public class EvaAccountAutoConfiguration {
}
