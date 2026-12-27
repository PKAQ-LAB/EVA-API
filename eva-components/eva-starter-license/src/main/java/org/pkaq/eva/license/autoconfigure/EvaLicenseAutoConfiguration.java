package org.pkaq.eva.license.autoconfigure;

import org.pkaq.eva.license.LicenseCheckInterceptor;
import org.pkaq.eva.license.LicenseManagerHolder;
import org.pkaq.eva.license.LicenseProperties;
import org.pkaq.eva.license.LicenseVerify;
import org.pkaq.eva.license.config.WebConfigurer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * 注册许可安装与请求校验。
 * 由 eva-starter-license 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@Import({
        LicenseCheckInterceptor.class, LicenseManagerHolder.class, LicenseProperties.class, LicenseVerify.class,
        WebConfigurer.class
})
public class EvaLicenseAutoConfiguration {
}
