package org.pkaq.core.license;

import lombok.Data;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 绑定许可证校验开关、证书路径和公钥库访问参数。
 *
 * @author PKAQ
 */
@Data
@Component
@ConfigurationProperties("eva.license")
public class LicenseProperties {
    // 是否启用许可证校验
    private boolean enable;

    // 公钥别名
    private String alias;

    // 公钥库访问密码
    @ToString.Exclude
    private String keystorePwd;

    // 资源目录中的公钥库路径
    private String path;

    // 证书路径
    private String license;

    // 项目名
    private String subject;
}
