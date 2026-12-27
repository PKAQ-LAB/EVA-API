package org.pkaq.eva.file.minio;

import io.minio.BucketExistsArgs;
import io.minio.CopyObjectArgs;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.SetBucketPolicyArgs;
import io.minio.SourceObject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Date;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.util.date.DateUtils;
import org.pkaq.eva.core.util.file.FileToolCodes;
import org.pkaq.eva.core.util.file.FileTypeUtils;
import org.pkaq.eva.core.util.file.ImageUtils;
import org.pkaq.eva.file.UploadCodes;
import org.pkaq.eva.file.condition.MinIOCondition;
import org.pkaq.eva.file.util.FileTransactions;
import org.pkaq.eva.web.upload.provider.FileProvider;
import org.springframework.context.annotation.Conditional;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件上传工具类 - 使用MinIO
 *
 * @author PKAQ
 */
@Slf4j
@Component
@Conditional(MinIOCondition.class)
@RequiredArgsConstructor
public class MinIOFileUtil implements FileProvider {
    // 缩略图前缀
    private static final String THUMBNAIL_NAME = "thumbnail_";

    // 旧版临时桶
    private static final String TEMP = "_temp";

    // 旧版正式桶
    private static final String STORAGE = "_storage";

    // MinIO 客户端
    private final MinioClient minioClient;

    /**
     * 检查旧版 MinIO 临时上传入口。
     * 当前适配器没有可用的临时对象写入规则，拒绝返回未保存的标识。
     */
    @Override
    public String upload(MultipartFile file, String path) throws Exception {
        try (InputStream input = file.getInputStream()) {
            // 延续未知格式的错误语义，识别完成后释放上传流。
            if (null == FileTypeUtils.getType(input)) {
                throw new IOException(UploadCodes.FILETYPE_NOT_SUPPORTED.getMsg());
            }
        }
        throw new UnsupportedOperationException("旧版 MinIO 未实现临时文件上传");
    }


    /**
     * 将文件从缓存目录移动到storage目录
     * 将临时上传内容转入正式存储。
     *
     * @param filenames
     * @return
     */
    @Override
    public List<String> storage(String... filenames) {
        // 按文件名逐一定位待处理的存储对象
        for (String fileName : filenames) {
            try {
                minioClient.copyObject(
                        CopyObjectArgs.builder()
                                .bucket(fileName)
                                .object(fileName)
                                .source(SourceObject.builder()
                                        .bucket(TEMP)
                                        .object(fileName)
                                        .build())
                                .build());

                //删除临时桶的文件
                removeMinio(TEMP, fileName);
            } catch (Exception e) {
                throw new BizException(UploadCodes.FILESAVE_ERROR);
            }
        }
        return List.of(filenames);
    }

    /**
     * 将文件从缓存目录移动到storage目录并生成缩略图
     * 在保存原文件的同时处理缩略图。
     *
     * @param filenames
     */
    @Override
    public void storageWithThumbnail(float scale, String... filenames) {
        // 转正失败必须终止缩略图处理，避免业务继续使用无效对象。
        for (String fileName : filenames) {
            storage(fileName);
            var request = GetObjectArgs.builder().bucket(STORAGE).object(fileName).build();
            try (GetObjectResponse input = minioClient.getObject(request)) {
                var thumbnail = new ByteArrayOutputStream();
                ImageUtils.scale(input, thumbnail, scale);
                String name = fileName.substring(fileName.lastIndexOf('/') + 1);
                uploadObject(new ByteArrayInputStream(thumbnail.toByteArray()), fileName,
                        fileName.replace(name, THUMBNAIL_NAME + name), false, MediaType.IMAGE_PNG_VALUE);
            } catch (Exception exception) {
                throw new BizException(UploadCodes.FILESAVE_ERROR);
            }
        }
    }

    /**
     * 生成缩略图
     * 按图像缩放要求处理原始文件。
     *
     * @param file
     * @param scale
     */
    @Override
    public void thumbnail(File file, float scale) {
        throw new UnsupportedOperationException("MinIO provider does not support local File thumbnails");
    }

    /**
     * 生成缩略图
     * 按图像缩放要求处理原始文件。
     *
     * @param file
     * @param dest
     * @param scale
     */
    @Override
    public void thumbnail(File file, File dest, float scale) {
        throw new UnsupportedOperationException("MinIO provider does not support local File thumbnails");
    }

    /**
     * 从持久目录删除文件
     * 按存储路径定位需要移除的文件。
     */
    @Override
    public void delFromStorage(String fileName) {
        String name = fileName.substring(fileName.lastIndexOf('/') + 1);
        FileTransactions.afterCommit(fileName, () -> {
            removeMinio(fileName, fileName);
            removeMinio(fileName, fileName.replace(name, THUMBNAIL_NAME + name));
        });
    }


    /**
     * 清除当前时间-2小时前的缓存图片
     * 该存储实现未执行临时对象清理。
     */
    @Override
    public void tempClean() {
        // minio桶可以设置自动对象过期 自动删除过期对象
    }

    /**
     * 默认从持久桶下载
     * 按文件标识定位存储内容，提供给下载请求。
     */
    @Override
    public void downLoad(String fileName, OutputStream out) {
        try (GetObjectResponse in = minioClient.getObject(
                GetObjectArgs.builder().bucket(fileName).object(fileName).build())) {
            in.transferTo(out);
        } catch (Exception exception) {
            throw new BizException(UploadCodes.FILEIO_ERROR);
        }
    }

    /**
     * 查看存储桶是否存在
     * 根据桶名检查目标存储空间是否已创建。
     */
    public boolean bucketExists(String bucketName) {
        try {
            return this.minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build());
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return false;
        }
    }

    /**
     * 创建桶
     * 为后续文件写入准备指定名称的存储桶。
     */
    public void createBucket(String bucketName) {
        try {
            // 存储桶已存在时不重复创建
            if (!bucketExists(bucketName))
                this.minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
        } catch (Exception e) {
            log.error("创建桶[{}]失败：[{}]", bucketName, e.getMessage());
            log.error(e.getMessage(), e);
        }
    }

    /**
     * 以流的方式上传文件到持久桶</br>
     * 文件名：文件夹路径+文件名
     *
     * @param in       文件流
     * @param fileName 文件名
     * @return
     */
    public String uploadObject(InputStream in, String fileName) {
        return uploadObject(in, fileName, fileName, true, MediaType.APPLICATION_OCTET_STREAM_VALUE);
    }

    /**
     * 以流的方式上传文件</br>
     * 文件名：文件夹路径+文件名
     *
     * @param in         文件流
     * @param bucketName 存储桶名
     * @param fileName   文件名
     * @return
     */
    public String uploadObject(InputStream in, String bucketName, String fileName) {
        return uploadObject(in, bucketName, fileName, true, MediaType.APPLICATION_OCTET_STREAM_VALUE);
    }

    /**
     * 以流的方式上传文件</br>
     * 文件名：文件夹路径+文件名
     *
     * @param in          文件流
     * @param bucketName  存储桶名
     * @param fileName    文件名
     * @param formatName  是否需要格式化文件名 即把文件名格式化成：文件夹名/文件名
     * @param contentType 文件的类型
     * @return
     */
    public String uploadObject(InputStream in, String bucketName, String fileName,
                               boolean formatName, String contentType) {
        String key = formatName ? DateUtils.format(new Date(), "yyyy-MM/dd") + "/" + fileName : fileName;
        try (in) {
            minioClient.putObject(PutObjectArgs.builder().bucket(bucketName).object(key)
                    .stream(in, -1L, 5L * 1024 * 1024).contentType(contentType).build());
            return key;
        } catch (Exception exception) {
            throw new BizException(UploadCodes.FILESAVE_ERROR);
        }
    }

    /**
     * 删除文件
     * 将存储桶和对象路径提交给 MinIO 客户端。
     */
    public void removeMinio(String bucketName, String fileName) {
        try {
            this.minioClient.removeObject(RemoveObjectArgs.builder().bucket(bucketName).object(fileName).build());
        } catch (Exception e) {
            throw new BizException(FileToolCodes.FILEDEL_ERROR);
        }
    }

    /**
     * 设置桶的权限
     * 将访问策略应用到目标存储桶。
     */
    public void setBucketPolicy(String bucketName, String policyJson) {
        try {
            this.minioClient.setBucketPolicy(
                    SetBucketPolicyArgs.builder().bucket(bucketName).config(policyJson).build());
        } catch (Exception e) {
            log.error(e.getMessage(), e);
        }
    }
}
