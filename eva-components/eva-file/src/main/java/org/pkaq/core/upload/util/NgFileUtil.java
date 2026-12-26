package org.pkaq.core.upload.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.constant.UploadConstants;
import org.pkaq.core.exception.BizException;
import org.pkaq.core.upload.UploadCodes;
import org.pkaq.core.upload.UploadProperties;
import org.pkaq.core.upload.condition.DefaultNgCondition;
import org.pkaq.core.upload.provider.FileProvider;
import org.pkaq.core.util.Snowflake;
import org.pkaq.core.util.date.DateUtils;
import org.pkaq.core.util.file.FileUtils;
import org.pkaq.core.util.file.ImageUtils;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 文件上传工具类
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Conditional(DefaultNgCondition.class)
public class NgFileUtil implements FileProvider {

    private static final String THUMBNAIL_NAME = "thumbnail_";
    private static final long SNOW = 16;
    private static final long FLAKE = 18;

    // 分布式主键生成器
    private final Snowflake snowflake = new Snowflake(SNOW, FLAKE);

    // 应用缓存管理器
    private final CacheManager cacheManager;

    // 文件上传与存储配置
    private final UploadProperties upload;


    /**
     * 文件上传 默认上传到配置的tmp目录
     * 接收上传文件并返回后续存储使用的标识。
     *
     * @param file
     * @return
     */
    @Override
    public String upload(MultipartFile file, String path) {
        // 上传图片名
        String fileName = file.getOriginalFilename();
        // 后缀名
        String suffixName = "";
        // 新图片名
        String newFileName = "";

        // 根据原始文件名识别待上传的文件类型
        if (StringUtils.hasText(fileName)) {
            suffixName = fileName.substring(fileName.lastIndexOf(".") + 1).toLowerCase();
            newFileName = snowflake.nextId() + "." + suffixName;
        } else {
            log.error(UploadCodes.FILEIO_ERROR.getMsg());
            throw new BizException(UploadCodes.FILENAME_ERROR);
        }
        // 判断上传文件是否符合格式
        if (upload.getAllowSuffixName().toLowerCase().contains(suffixName)) {
            String destPath = upload.getTempPath();

            // 统一目录末尾的分隔符，避免路径拼接错误
            if (StringUtils.hasText(destPath) && !destPath.endsWith("/")) {
                destPath += "/";
            }

            // 创建临时文件夹
            File tempFile = new File(destPath + newFileName);

            // 首次上传时按需创建父目录
            if (!tempFile.getParentFile().exists()) {
                tempFile.getParentFile().mkdir();
            }
            // 存储文件
            try {
                file.transferTo(tempFile);
                tempFile.setReadable(true, false);
            } catch (Exception e) {
                log.error(UploadCodes.FILEIO_ERROR.getMsg());
                throw new BizException(UploadCodes.FILESAVE_ERROR);
            }
        } else {
            log.error(UploadCodes.FILETYPE_NOT_SUPPORTED.getMsg());
            throw new BizException(UploadCodes.FILETYPE_NOT_SUPPORTED);
        }

        // 放入缓存
        this.cachePut(newFileName);

        return newFileName;
    }

    /**
     * 将图片从缓存目录移动到storage目录
     * 将临时上传内容转入正式存储。
     *
     * @param filenames
     * @return
     */
    @Override
    public List<String> storage(String... filenames) throws IOException {
        String tempPath = upload.getTempPath();

        // 逐个把临时文件转入目标位置
        for (String filename : filenames) {
            File sourceFile = new File(tempPath, filename);

            // 跳过已被清理或转移的临时源文件
            if (!sourceFile.exists()) {
                continue;
            }
            File distFile = new File(upload.getStoragePath(), filename);
            FileUtils.move(sourceFile, distFile, true);
            distFile.setReadable(true, false);
        }

        return null;
    }

    /**
     * 将图片从缓存目录移动到storage目录并生成缩略图
     * 在保存原文件的同时处理缩略图。
     *
     * @param filenames
     */
    @Override
    public void storageWithThumbnail(float scale, String... filenames) throws IOException {
        String tempPath = upload.getTempPath();

        // 对每个原文件分别处理正式存储与缩略图
        for (String filename : filenames) {
            File sourceFile = new File(tempPath, filename);

            // 原图不存在时不尝试生成缩略图
            if (!sourceFile.exists()) continue;
            File distFile = new File(upload.getStoragePath(), filename);

            File distFileThumbnail = new File(upload.getStoragePath(), THUMBNAIL_NAME + filename);
            this.thumbnail(sourceFile, distFileThumbnail, scale);
            FileUtils.move(sourceFile, distFile, true);
            distFile.setReadable(true, false);
            distFileThumbnail.setReadable(true, false);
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
     * 从持久目录删除图片以及缩略图
     * 按存储路径定位需要移除的文件。
     *
     * @param fileName
     */
    @Override
    public void delFromStorage(String fileName) {
        String sotragePath = upload.getStoragePath();
        File sourceFile = new File(sotragePath, fileName);
        File sourceThumbnailFile = new File(sotragePath, THUMBNAIL_NAME + fileName);

        // 删除原图
        if (sourceFile.exists()) {
            sourceFile.delete();
        }
        // 删除缩略图
        if (sourceThumbnailFile.exists()) {
            sourceThumbnailFile.delete();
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
        File tempFileFolder = new File(upload.getTempPath());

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

        // 逐个定位缓存登记的临时文件
        for (String item : tmpFileList) {
            // 临时目录仍有内容时继续清理残留文件
            if (!FileUtils.isDirEmpty(tempFileFolder)) {
                FileUtils.del(new File(tempFileFolder, item));
            }
        }

        // 删除完毕 从缓存中移除此key
        cache.evict(k);
    }

    /**
     * 下载已保存的文件。
     * 当前适配器未向目标输出流写入文件内容。
     */
    @Override
    public void downLoad(String fileName, OutputStream out) {

    }

    /**
     * 将上传的图片写入缓存 根据清理机制同时会存在3个缓存
     * 即 当前时间-2 当前时间-1 当前时间
     * 清除时 会清除当前时间 - 2 的缓存
     *
     * @param v
     */
    private void cachePut(String v) {
        Cache cache = cacheManager.getCache(UploadConstants.CACHE_UPLOADFILES);

        String k = UploadConstants.FILE_CACHE_PREFIX + DateUtils.format(new Date(), "HH");

        Cache.ValueWrapper valueWrapper = cache.get(k);

        List<String> tmpFileList = null;

        // 首次登记临时文件时建立缓存清单
        if (null == valueWrapper) {
            tmpFileList = new ArrayList<>();
        } else {
            tmpFileList = (List<String>) valueWrapper.get();
        }

        // 缓存未携带可用列表时重新初始化容器
        if (null == tmpFileList) {
            tmpFileList = new ArrayList<>();
            cache.put(k, tmpFileList);
        }
        tmpFileList.add(v);
    }
}
