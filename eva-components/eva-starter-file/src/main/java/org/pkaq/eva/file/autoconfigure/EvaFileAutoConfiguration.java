package org.pkaq.eva.file.autoconfigure;

import org.pkaq.eva.file.UploadProperties;
import org.pkaq.eva.file.ctrl.FileUploadCtrl;
import org.pkaq.eva.file.job.DirTempFileCleanTask;
import org.pkaq.eva.file.minio.MinIOFileUtil;
import org.pkaq.eva.file.minio.MinioConfig;
import org.pkaq.eva.file.minio.MinioInit;
import org.pkaq.eva.file.rustfs.RustFsConfiguration;
import org.pkaq.eva.file.util.NgFileUtil;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * 注册上传接口与存储实现。
 * 由 eva-starter-file 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@Import({
        DirTempFileCleanTask.class, FileUploadCtrl.class, MinIOFileUtil.class, MinioConfig.class, MinioInit.class,
        NgFileUtil.class, RustFsConfiguration.class, UploadProperties.class
})
public class EvaFileAutoConfiguration {
}
