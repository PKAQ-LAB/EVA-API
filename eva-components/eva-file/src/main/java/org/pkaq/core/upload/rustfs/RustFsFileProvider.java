package org.pkaq.core.upload.rustfs;

import io.minio.CopyObjectArgs;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.SourceObject;
import io.minio.errors.MinioException;
import org.pkaq.core.exception.BizException;
import org.pkaq.core.upload.UploadCodes;
import org.pkaq.core.upload.provider.FileProvider;
import org.pkaq.core.util.file.FileToolCodes;
import org.springframework.util.Assert;
import org.springframework.util.ClassUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 通过 S3 协议在 RustFS 私有桶内临时上传、转正、下载与删除文件。
 */
public final class RustFsFileProvider implements FileProvider {
    // 允许不安装 Spring 事务模块的宿主直接使用文件服务
    private static final boolean HAS_TRANSACTIONS = ClassUtils.isPresent(
            "org.springframework.transaction.support.TransactionSynchronizationManager",
            RustFsFileProvider.class.getClassLoader());

    // 宿主独立配置的对象存储客户端
    private final MinioClient client;

    // 已有私有桶，不允许请求指定桶名
    private final String bucket;

    // 按完整后缀匹配，避免短后缀误命中
    private final Set<String> suffixes;

    /**
     * 绑定 RustFS 私有桶与上传策略。
     * 缺少允许的文件类型时停止装配，避免默认放行全部后缀。
     */
    RustFsFileProvider(MinioClient client, String bucket, String allowed) {
        Assert.hasText(allowed, "请配置 eva.upload.allow-suffix-name");
        this.client = client;
        this.bucket = bucket;
        this.suffixes = Arrays.stream(allowed.toLowerCase(Locale.ROOT).split(","))
                .map(String::trim).filter(value -> !value.isEmpty()).collect(Collectors.toUnmodifiableSet());
        Assert.notEmpty(suffixes, "请配置 eva.upload.allow-suffix-name");
    }

    /**
     * 上传当前用户的临时文件并返回不含目录的标识。
     * 不采用请求中的路径，使用完整后缀白名单和随机名称构造临时对象键。
     */
    @Override
    public String upload(MultipartFile file, String path) throws IOException {
        RustFsKeys keys = RustFsKeys.current();

        // 空文件不能参与后续转正。
        if (null == file || file.isEmpty()) {
            throw new BizException(UploadCodes.FILEIO_ERROR);
        }
        String original = file.getOriginalFilename();

        // 缺少文件名或扩展名时无法执行类型校验。
        if (null == original || original.lastIndexOf('.') <= 0) {
            throw new BizException(UploadCodes.FILENAME_ERROR);
        }
        String suffix = original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);

        // 原始名称只参与后缀校验，不进入对象路径。
        if (!suffixes.contains(suffix)) {
            throw new BizException(UploadCodes.FILETYPE_NOT_SUPPORTED);
        }
        String name = UUID.randomUUID().toString().replace("-", "") + "." + suffix;
        String key = keys.temporary(name);
        try (InputStream input = file.getInputStream()) {
            put(key, input, file.getSize(), "application/octet-stream");
        }
        return name;
    }

    /**
     * 转正一批临时文件。
     * 校验整批标识后逐个复制，只有成功写入正式区才删除临时对象。
     */
    @Override
    public List<String> storage(String... filenames) throws IOException {
        promote(null, filenames);
        return List.of(filenames);
    }

    /**
     * 转正原图与头像缩略图。
     * 只接受缩小比例，避免任意放大图像耗尽内存。
     */
    @Override
    public void storageWithThumbnail(float scale, String... filenames) throws IOException {
        // 缩略图必须使用有效比例且不能超过原图尺寸。
        if (!Float.isFinite(scale) || scale <= 0 || scale > 1) {
            throw new BizException(UploadCodes.FILETYPE_NOT_SUPPORTED);
        }
        promote(scale, filenames);
    }

    /**
     * 按当前租户读取正式文件。
     * 保留调用方的输出流，读取或写出失败时报告文件错误。
     */
    @Override
    public void downLoad(String fileName, OutputStream out) {
        RustFsKeys keys = RustFsKeys.current();
        String key = null != fileName && fileName.startsWith("thumbnail_")
                ? keys.thumbnail(fileName.substring("thumbnail_".length())) : keys.stored(fileName);
        try (InputStream input = open(key)) {
            input.transferTo(out);
        } catch (IOException | MinioException exception) {
            throw new BizException(UploadCodes.FILEIO_ERROR);
        }
    }

    /**
     * 清理当前租户的正式文件及同名缩略图。
     * 在调用时验证并固定两个键，事务回滚时保留原对象。
     */
    @Override
    public void delFromStorage(String fileName) {
        RustFsKeys keys = RustFsKeys.current();
        String original = keys.stored(fileName);
        String thumbnail = keys.thumbnail(fileName);
        Runnable deletion = () -> {
            remove(thumbnail);
            remove(original);
        };

        // 只有安装了事务模块的应用才加载事务回调支持。
        if (HAS_TRANSACTIONS) {
            RustFsDeletion.afterCommit(fileName, deletion);
        } else {
            deletion.run();
        }
    }

    /**
     * 说明临时文件清理方式。
     * 临时对象由私有桶的 temp/ 前缀生命周期规则清理，应用不扫描其他租户。
     */
    @Override
    public void tempClean() {
        throw new UnsupportedOperationException("请通过 RustFS 的 temp/ 前缀生命周期规则清理临时对象");
    }

    /**
     * 拒绝对宿主本地文件操作。
     * 对象存储缩略图通过临时文件标识转正时生成。
     */
    @Override
    public void thumbnail(File file, float scale) {
        throw new UnsupportedOperationException("请使用 storageWithThumbnail 处理 RustFS 对象");
    }

    /**
     * 拒绝将对象存储缩略图写入任意本地路径。
     * 缩略图与原图保存在同一租户的正式目录。
     */
    @Override
    public void thumbnail(File file, File dest, float scale) {
        throw new UnsupportedOperationException("请使用 storageWithThumbnail 处理 RustFS 对象");
    }

    /**
     * 按调用人的临时空间执行转正。
     * 先验证图片并准备缩略图，复制与附属写入均成功后才移除临时文件。
     */
    private void promote(Float scale, String[] filenames) throws IOException {
        RustFsKeys keys = RustFsKeys.current();
        Arrays.stream(filenames).forEach(RustFsKeys::validate);

        // 每个对象单独完成转正，禁止选择其他用户的临时文件。
        for (String name : filenames) {
            String source = keys.temporary(name);
            try {
                byte[] thumbnail = null;

                // 头像业务需要在原图转正前完成格式与尺寸校验。
                if (null != scale) {
                    try (InputStream input = open(source)) {
                        thumbnail = RustFsThumbnail.create(input, scale);
                    }
                }
                client.copyObject(CopyObjectArgs.builder().bucket(bucket).object(keys.stored(name))
                        .source(SourceObject.builder().bucket(bucket).object(source).build()).build());

                // 通用缩放工具始终输出 PNG，不沿用原图的内容类型。
                if (null != thumbnail) {
                    put(keys.thumbnail(name), new ByteArrayInputStream(thumbnail), thumbnail.length, "image/png");
                }
                remove(source);
            } catch (MinioException | IOException exception) {
                // SDK 原始异常包含请求头和对象路径，不向上层日志传递。
                throw new IOException(UploadCodes.FILESAVE_ERROR.getMsg());
            }
        }
    }

    /**
     * 打开已校验的对象输入流。
     * 调用方在下载或生成缩略图后关闭连接。
     */
    private InputStream open(String key) throws MinioException {
        return client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build());
    }

    /**
     * 按实际长度流式上传。
     * 写入失败时抛出异常，不向调用方返回未保存的文件标识。
     */
    private void put(String key, InputStream input, long length, String type) throws IOException {
        try {
            client.putObject(PutObjectArgs.builder().bucket(bucket).object(key)
                    .stream(input, length, -1L).contentType(type).build());
        } catch (MinioException exception) {
            throw new IOException(UploadCodes.FILESAVE_ERROR.getMsg());
        }
    }

    /**
     * 移除已确认的单个对象。
     * 拒绝或网络错误向上抛出，避免将清理失败当作成功。
     */
    private void remove(String key) {
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (MinioException exception) {
            throw new BizException(FileToolCodes.FILEDEL_ERROR);
        }
    }
}
