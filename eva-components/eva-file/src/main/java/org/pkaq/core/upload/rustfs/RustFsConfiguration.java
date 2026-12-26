package org.pkaq.core.upload.rustfs;

import io.minio.MinioClient;
import org.pkaq.core.upload.UploadProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.Assert;

/**
 * 按宿主选择装配 RustFS，复用 S3 客户端且不创建桶或修改访问策略。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "eva.file.type", havingValue = "rustfs")
@EnableConfigurationProperties(RustFsProperties.class)
public class RustFsConfiguration {
    /**
     * 创建私有桶访问客户端。
     * 连接参数不完整时只提示配置项名称，不向日志输出密钥。
     */
    @Bean(destroyMethod = "close")
    MinioClient rustFsClient(RustFsProperties config) {
        Assert.hasText(config.getEndpoint(), "请配置 eva.upload.rustfs.endpoint");
        Assert.hasText(config.getAccessKey(), "请配置 eva.upload.rustfs.access-key");
        Assert.hasText(config.getSecretKey(), "请配置 eva.upload.rustfs.secret-key");
        Assert.hasText(config.getRegion(), "请配置 eva.upload.rustfs.region");
        Assert.hasText(config.getBucket(), "请配置 eva.upload.rustfs.bucket");
        return MinioClient.builder()
                .endpoint(config.getEndpoint())
                .credentials(config.getAccessKey(), config.getSecretKey())
                .region(config.getRegion())
                .build();
    }

    /**
     * 注册通用文件接口的 RustFS 实现。
     * 绑定独立客户端和宿主允许的文件后缀，禁止客户端自行选择存储桶。
     */
    @Bean
    RustFsFileProvider rustFsFileProvider(@Qualifier("rustFsClient") MinioClient client,
                                          RustFsProperties config, UploadProperties upload) {
        return new RustFsFileProvider(client, config.getBucket(), upload.getAllowSuffixName());
    }
}
