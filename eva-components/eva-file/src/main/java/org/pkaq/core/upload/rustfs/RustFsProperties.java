package org.pkaq.core.upload.rustfs;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 绑定 RustFS 私有桶的访问参数，不在对象字符串中输出凭据。
 */
@Getter
@Setter
@ConfigurationProperties("eva.upload.rustfs")
public class RustFsProperties {
    // 对象存储的 S3 接口地址
    private String endpoint;

    // 服务账号访问标识
    private String accessKey;

    // 服务账号访问密钥
    private String secretKey;

    // 宿主预先创建的专用私有桶
    private String bucket;

    // 服务端签名区域
    private String region = "us-east-1";
}
