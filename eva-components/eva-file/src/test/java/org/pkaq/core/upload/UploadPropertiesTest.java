package org.pkaq.core.upload;

import org.junit.jupiter.api.Test;
import org.pkaq.core.upload.ctrl.FileUploadCtrl;
import org.pkaq.core.upload.job.DirTempFileCleanTask;
import org.pkaq.core.upload.provider.FileProvider;
import org.pkaq.core.upload.util.NgFileUtil;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证上传模块独立绑定本地目录与 MinIO 配置。
 */
class UploadPropertiesTest {
    // 只装配配置绑定器和上传配置，不连接外部存储
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(UploadProperties.class);

    /**
     * 验证目录模式与退役选择器的行为。
     * 未配置时保留目录上传与清理，旧配置不能意外写入本地磁盘。
     */
    @Test
    void selectsOnlyDirectoryStorage() {
        var files = runner.withBean(ConcurrentMapCacheManager.class, ConcurrentMapCacheManager::new)
                .withUserConfiguration(NgFileUtil.class, DirTempFileCleanTask.class, FileUploadCtrl.class);
        files.run(context -> {
            assertThat(context).hasSingleBean(NgFileUtil.class);
            assertThat(context).hasSingleBean(DirTempFileCleanTask.class);
            assertThat(context).hasSingleBean(FileUploadCtrl.class);
        });
        files.withPropertyValues("eva.file.type=dfs").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(FileProvider.class);
            assertThat(context).doesNotHaveBean(DirTempFileCleanTask.class);
            assertThat(context).doesNotHaveBean(FileUploadCtrl.class);
        });
    }

    /**
     * 核对原有上传配置键。
     * 按宿主的短横线写法绑定普通字段和嵌套对象，确认访问标识和密钥分开读取。
     */
    @Test
    void bindsUploadSettings() {
        runner.withPropertyValues(
                        "eva.upload.type=ng",
                        "eva.upload.temp-path=upload/temp",
                        "eva.upload.storage-path=upload/storage",
                        "eva.upload.allow-suffix-name=jpg,png",
                        "eva.upload.min-io.url=https://minio.example.invalid",
                        "eva.upload.min-io.access=test-access",
                        "eva.upload.min-io.secret=test-secret")
                .run(context -> {
                    assertThat(context).hasSingleBean(UploadProperties.class);
                    UploadProperties upload = context.getBean(UploadProperties.class);
                    assertThat(upload.getType()).isEqualTo("ng");
                    assertThat(upload.getTempPath()).isEqualTo("upload/temp");
                    assertThat(upload.getStoragePath()).isEqualTo("upload/storage");
                    assertThat(upload.getAllowSuffixName()).isEqualTo("jpg,png");
                    assertThat(upload.getMinIo().getUrl()).isEqualTo("https://minio.example.invalid");
                    assertThat(upload.getMinIo().getAccess()).isEqualTo("test-access");
                    assertThat(upload.getMinIo().getSecret()).isEqualTo("test-secret");
                    assertThat(upload.toString()).doesNotContain("test-access", "test-secret");
                });
    }

    /**
     * 核对缺省上传参数。
     * 未指定配置时不生成存储路径或对象存储连接信息。
     */
    @Test
    void preservesEmptySettings() {
        runner.run(context -> {
            UploadProperties upload = context.getBean(UploadProperties.class);
            assertThat(upload.getType()).isNull();
            assertThat(upload.getTempPath()).isNull();
            assertThat(upload.getStoragePath()).isNull();
            assertThat(upload.getAllowSuffixName()).isNull();
            assertThat(upload.getMinIo()).isNull();
        });
    }
}
