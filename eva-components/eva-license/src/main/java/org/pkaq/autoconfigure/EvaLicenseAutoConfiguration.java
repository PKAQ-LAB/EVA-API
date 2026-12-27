package org.pkaq.autoconfigure;

import org.pkaq.config.WebConfigurer;
import org.pkaq.license.LicenseCheckInterceptor;
import org.pkaq.license.LicenseManagerHolder;
import org.pkaq.license.LicenseProperties;
import org.pkaq.license.LicenseVerify;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * 注册许可安装与请求校验。
 * 由 eva-license 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@Import({
        LicenseCheckInterceptor.class, LicenseManagerHolder.class, LicenseProperties.class, LicenseVerify.class,
        WebConfigurer.class
})
public class EvaLicenseAutoConfiguration {
}
