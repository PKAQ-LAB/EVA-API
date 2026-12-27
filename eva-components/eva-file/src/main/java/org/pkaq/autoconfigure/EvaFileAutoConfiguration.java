package org.pkaq.autoconfigure;

import org.pkaq.core.upload.UploadProperties;
import org.pkaq.core.upload.ctrl.FileUploadCtrl;
import org.pkaq.core.upload.job.DirTempFileCleanTask;
import org.pkaq.core.upload.minio.MinIOFileUtil;
import org.pkaq.core.upload.minio.MinioConfig;
import org.pkaq.core.upload.minio.MinioInit;
import org.pkaq.core.upload.rustfs.RustFsConfiguration;
import org.pkaq.core.upload.util.NgFileUtil;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * 注册上传接口与存储实现。
 * 由 eva-file 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@Import({
        DirTempFileCleanTask.class, FileUploadCtrl.class, MinIOFileUtil.class, MinioConfig.class, MinioInit.class,
        NgFileUtil.class, RustFsConfiguration.class, UploadProperties.class
})
public class EvaFileAutoConfiguration {
}
