package org.pkaq.core.upload;

import lombok.Data;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 绑定文件上传模块的临时目录、存储位置和对象存储连接参数。
 *
 * @author PKAQ
 */
@Data
@Component
@ConfigurationProperties("eva.upload")
public class UploadProperties {
    // MinIO 对象存储配置
    private MinIo minIo;

    // 使用的存储类型
    private String type;

    // 上传存储临时路径
    private String tempPath;

    // 上传存储路径
    private String storagePath;

    // 后缀名集
    private String allowSuffixName;

    // DFS 服务器地址
    private String serverUrl;

    /**
     * 配置 MinIO 对象存储服务地址与访问凭据。
     */
    @Data
    public static class MinIo {
        // MinIO 对象存储服务地址
        private String url;

        // 对象存储访问标识
        @ToString.Exclude
        private String access;

        // MinIO 对象存储访问密钥
        @ToString.Exclude
        private String secret;
    }
}
