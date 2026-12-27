package org.pkaq.eva.file.util;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.util.Snowflake;
import org.pkaq.eva.core.util.date.DateUtils;
import org.pkaq.eva.core.util.file.FileToolCodes;
import org.pkaq.eva.core.util.file.ImageUtils;
import org.pkaq.eva.file.UploadCodes;
import org.pkaq.eva.file.UploadProperties;
import org.pkaq.eva.file.condition.DefaultNgCondition;
import org.pkaq.eva.file.constant.UploadConstants;
import org.pkaq.eva.web.upload.provider.FileProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * 管理本地临时文件、正式文件与头像缩略图。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Conditional(DefaultNgCondition.class)
public class NgFileUtil implements FileProvider {

    // 仅允许受控目录中的单个文件名，兼容历史编号和缩略图。
    private static final Pattern FILE_NAME = Pattern.compile("[a-zA-Z0-9_-]+(?:[.][a-zA-Z0-9_-]+)+");

    // 缩略图沿用正式文件名并添加固定前缀。
    private static final String THUMBNAIL_NAME = "thumbnail_";

    // 保留现有节点号。
    private static final long SNOW = 16;

    // 保留现有时间基准。
    private static final long FLAKE = 18;

    // 分布式主键生成器
    private final Snowflake snowflake = new Snowflake(SNOW, FLAKE);

    // 应用缓存管理器
    private final CacheManager cacheManager;

    // 文件上传与存储配置
    private final UploadProperties upload;

    /**
     * 接收本地临时文件。
     * 仅保留白名单内的完整后缀，客户端路径不参与磁盘定位。
     */
    @Override
    public String upload(MultipartFile file, String path) {
        // 空内容不能转为正式文件。
        if (null == file || file.isEmpty()) {
            throw new BizException(UploadCodes.FILEIO_ERROR);
        }
        String original = file.getOriginalFilename();

        // 没有有效后缀时无法校验类型。
        if (null == original || original.lastIndexOf('.') <= 0) {
            throw new BizException(UploadCodes.FILENAME_ERROR);
        }
        String suffix = original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String allowed = upload.getAllowSuffixName();

        // 采用完整后缀匹配，避免子串误命中。
        if (!StringUtils.hasText(allowed)
                || Arrays.stream(allowed.split(",")).map(String::trim).noneMatch(suffix::equalsIgnoreCase)) {
            throw new BizException(UploadCodes.FILETYPE_NOT_SUPPORTED);
        }
        String name = snowflake.nextId() + "." + suffix;
        Path temporary = resolve(upload.getTempPath(), name);
        try (var input = file.getInputStream()) {
            Files.createDirectories(temporary.getParent());
            Files.copy(input, temporary);
        } catch (IOException exception) {
            throw new BizException(UploadCodes.FILESAVE_ERROR, exception);
        }
        cachePut(name);
        return name;
    }

    /**
     * 转正普通文件。
     * 全部转正成功后按输入顺序返回文件标识。
     */
    @Override
    public List<String> storage(String... filenames) throws IOException {
        promote(null, filenames);
        return List.of(filenames);
    }

    /**
     * 转正头像与缩略图。
     * 在写入正式目录前校验缩放比例，保留原始名称。
     */
    @Override
    public void storageWithThumbnail(float scale, String... filenames) throws IOException {
        // 缩略图不能放大或使用无效比例。
        if (!Float.isFinite(scale) || scale <= 0 || scale > 1) {
            throw new BizException(UploadCodes.FILETYPE_NOT_SUPPORTED);
        }
        promote(scale, filenames);
    }

    /**
     * 将临时文件转入正式目录。
     * 预检整批文件，禁止覆盖已有内容，失败和回滚时还原本次移走的文件。
     */
    private void promote(Float scale, String[] filenames) throws IOException {
        List<Runnable> restores = new ArrayList<>();

        // 先确认所有源文件可用，避免因缺失文件导致前半批已移走。
        for (String name : filenames) {
            Path source = resolve(upload.getTempPath(), name);

            // 不允许缺失、目录或链接作为待转正文件。
            if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException(UploadCodes.FILESAVE_ERROR.getMsg());
            }
        }
        try {
            // 每个文件只移动一次，原位置用于业务回滚后重新提交。
            for (String name : filenames) {
                Path source = resolve(upload.getTempPath(), name);
                Path stored = resolve(upload.getStoragePath(), name);
                Files.createDirectories(stored.getParent());

                // 临时和正式目录不能指向同一位置。
                if (Files.isSameFile(source.getParent(), stored.getParent())) {
                    throw new IOException(UploadCodes.FILESAVE_ERROR.getMsg());
                }
                Files.move(source, stored);
                restores.add(() -> restore(stored, source));
                stored.toFile().setReadable(true, false);

                // 仅头像需要生成缩略图，已存在的文件不可被覆盖或回滚清理。
                if (null != scale) {
                    Path thumbnail = resolve(upload.getStoragePath(), THUMBNAIL_NAME + name);
                    try (var input = Files.newInputStream(stored, LinkOption.NOFOLLOW_LINKS);
                         var output = Files.newOutputStream(thumbnail, StandardOpenOption.CREATE_NEW)) {
                        restores.add(() -> restore(thumbnail, null));
                        ImageUtils.scale(input, output, scale);
                    }
                    thumbnail.toFile().setReadable(true, false);
                }
            }
            FileTransactions.afterRollback(() -> restores.reversed().forEach(Runnable::run));
        } catch (IOException | RuntimeException exception) {
            restores.reversed().forEach(Runnable::run);
            throw exception;
        }
    }

    /**
     * 撤销一次文件转正。
     * 将原图移回临时区并删除本次创建的缩略图，清理异常不覆盖原始失败。
     */
    private void restore(Path stored, Path temporary) {
        try {
            // 缩略图在转正时生成，不对应临时文件。
            if (null == temporary) {
                Files.deleteIfExists(stored);
            } else {
                Files.move(stored, temporary);
            }
        } catch (IOException exception) {
            log.warn("文件转正回滚失败，请核对文件标识 {}", stored.getFileName(), exception);
        }
    }

    /**
     * 根据文件标识定位受控目录内的文件。
     * 禁止目录穿越、绝对路径、符号链接和回退至当前工作目录。
     */
    private Path resolve(String root, String name) {
        // 只接受配置目录和单段文件标识。
        if (!StringUtils.hasText(root) || null == name || !FILE_NAME.matcher(name).matches()) {
            throw new BizException(UploadCodes.FILENAME_ERROR);
        }
        Path file = Path.of(root).resolve(name);

        // 目录或链接不能参与下载、删除和转正。
        if (Files.isSymbolicLink(file) || Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new BizException(UploadCodes.FILENAME_ERROR);
        }
        return file;
    }

    /**
     * 生成缩略图
     * 按图像缩放要求处理原始文件。
     *
     * @param file
     * @param scale
     */
    @Override
    public void thumbnail(File file, float scale) throws IOException {
        File destFile = new File(file.getParent(), THUMBNAIL_NAME + file.getName());
        ImageUtils.scale(file, destFile, scale);
        destFile.setReadable(true, false);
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
    public void thumbnail(File file, File dest, float scale) throws IOException {
        ImageUtils.scale(file, dest, scale);
    }

    /**
     * 删除已替换的原图及缩略图。
     * 在当前业务事务成功提交后再执行，无事务时立即删除。
     */
    @Override
    public void delFromStorage(String fileName) {
        Path stored = resolve(upload.getStoragePath(), fileName);
        Path thumbnail = resolve(upload.getStoragePath(), THUMBNAIL_NAME + fileName);
        FileTransactions.afterCommit(fileName, () -> {
            delete(thumbnail);
            delete(stored);
        });
    }

    /**
     * 删除指定单个文件。
     * 文件已不存在时视作完成，其他失败必须告知调用方。
     */
    private void delete(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException exception) {
            throw new BizException(FileToolCodes.FILEDEL_ERROR, exception);
        }
    }

    /**
     * 清除当前时间-2小时前的缓存图片
     * 按临时文件的保留策略清理过期内容。
     */
    @Override
    public void tempClean() {
        // 上传目录配置缺失时不启动文件清理
        if (null == upload.getTempPath()) {
            return;
        }

        Cache cache = cacheManager.getCache(UploadConstants.CACHE_UPLOADFILES);

        String k = UploadConstants.FILE_CACHE_PREFIX + DateUtils.format(DateUtils.addHours(new Date(), -2), "HH");
        List<String> tmpFileList = new ArrayList<>();

        Cache.ValueWrapper valueWrapper = cache.get(k);

        // 命中缓存时取回本轮临时文件清单
        if (null != valueWrapper) {
            tmpFileList = (List<String>) valueWrapper.get();
        }

        // 清单为空时避免无效的磁盘访问
        if (CollectionUtils.isEmpty(tmpFileList)) {
            return;
        }

        // 仅清理缓存登记的临时文件，禁止递归删除目录。
        for (String item : tmpFileList) {
            delete(resolve(upload.getTempPath(), item));
        }
        cache.evict(k);
    }

    /**
     * 下载业务授权后的正式文件。
     * 流式输出内容，由调用方负责关闭响应流。
     */
    @Override
    public void downLoad(String fileName, OutputStream out) {
        Path file = resolve(upload.getStoragePath(), fileName);
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            input.transferTo(out);
        } catch (IOException exception) {
            throw new BizException(UploadCodes.FILEIO_ERROR, exception);
        }
    }

    /**
     * 登记本小时上传的临时文件。
     * 追加后写回缓存，兼容需要序列化的缓存实现。
     */
    private void cachePut(String name) {
        Cache cache = cacheManager.getCache(UploadConstants.CACHE_UPLOADFILES);
        String key = UploadConstants.FILE_CACHE_PREFIX + DateUtils.format(new Date(), "HH");
        List<String> current = cache.get(key, List.class);
        List<String> files = null == current ? new ArrayList<>() : new ArrayList<>(current);
        files.add(name);
        cache.put(key, files);
    }
}
