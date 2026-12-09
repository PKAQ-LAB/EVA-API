package org.pkaq.core.upload.minio;

import io.minio.MinioClient;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.exception.BizException;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.properties.File;
import org.pkaq.core.upload.condition.MinIOCondition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * 根据对象存储配置创建 MinIO 访问客户端。
 * @author PKAQ
 */
@Configuration
@RequiredArgsConstructor
@Conditional(MinIOCondition.class)
public class MinioConfig {
    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 初始化MinioClient和存储桶
     * 校验端点及认证配置后初始化 MinIO 连接。
     */
    @Bean
    public MinioClient minioClient() {
        File upload = evaConfig.getUpload();

        // 建立对象存储连接前核对服务地址
        if (!StringUtils.hasText(upload.getMinIo().getUrl())) {
            throw new BizException("请配置eva.file.minio.minio_url");
        }

        // 没有访问键时无法创建认证客户端
        if (!StringUtils.hasText(upload.getMinIo().getAccess())) {
            throw new BizException("请配置eva.file.minio.minio_access");
        }

        // 未配置签名密钥时不初始化对象存储
        if (!StringUtils.hasText(upload.getMinIo().getSecret())) {
            throw new BizException("请配置eva.file.minio.minio_secret");
        }

        //初始化MinioClient
        return MinioClient.builder()
                .endpoint(upload.getMinIo().getUrl())
                .credentials(upload.getMinIo().getAccess(), upload.getMinIo().getAccess())
                .build();
    }

}
