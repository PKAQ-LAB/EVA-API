package org.pkaq.core.properties;

import lombok.Data;

/**
 * 文件上传配置类
 *
 * @author PKAQ
 */
@Data
public class File {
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
    // DFS服务器地址
    private String serverUrl;

    /**
     * 配置 MinIO 对象存储服务地址与访问凭据。
     */
    @Data
    public static class MinIo {
        // MinIO 对象存储服务地址
        private String url;

        // 对象存储访问标识
        private String access;

        // MinIO 对象存储访问密钥
        private String secret;
    }

}
