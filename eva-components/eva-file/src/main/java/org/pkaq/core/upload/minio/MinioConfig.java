package org.pkaq.core.upload.minio;

import io.minio.MinioClient;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.exception.BizException;
import org.pkaq.core.upload.UploadProperties;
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
    // 上传模块的对象存储连接配置
    private final UploadProperties upload;

    /**
     * 初始化MinioClient和存储桶
     * 校验端点及认证配置后初始化 MinIO 连接。
     */
    @Bean
    public MinioClient minioClient() {
        // 建立对象存储连接前核对服务地址
        if (upload.getMinIo() == null || !StringUtils.hasText(upload.getMinIo().getUrl())) {
            throw new BizException("请配置eva.upload.min-io.url");
        }

        // 没有访问键时无法创建认证客户端
        if (!StringUtils.hasText(upload.getMinIo().getAccess())) {
            throw new BizException("请配置eva.upload.min-io.access");
        }

        // 未配置签名密钥时不初始化对象存储
        if (!StringUtils.hasText(upload.getMinIo().getSecret())) {
            throw new BizException("请配置eva.upload.min-io.secret");
        }

        //初始化MinioClient
        return MinioClient.builder()
                .endpoint(upload.getMinIo().getUrl())
                .credentials(upload.getMinIo().getAccess(), upload.getMinIo().getSecret())
                .build();
    }

}
