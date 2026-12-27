package org.pkaq.eva.web.upload.provider;


import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件上传接口
 */
public interface FileProvider {
    /**
     * 上传
     * 接收上传文件并返回后续存储使用的标识。
     *
     * @param file
     * @return
     */
    String upload(MultipartFile file, String path) throws Exception;

    /**
     * 存储
     * 将临时上传内容转入正式存储。
     *
     * @param filenames
     * @return
     */
    List<String> storage(String... filenames) throws IOException;

    /**
     * 存储图片并且生成缩略图
     * 在保存原文件的同时处理缩略图。
     *
     * @param scale
     * @param filenames
     */
    void storageWithThumbnail(float scale, String... filenames) throws IOException;

    /**
     * 生成缩略图
     * 按图像缩放要求处理原始文件。
     *
     * @param file
     * @param scale
     */
    void thumbnail(File file, float scale) throws IOException;

    /**
     * 生成缩略图,可指定缩放
     * 按图像缩放要求处理原始文件。
     *
     * @param file
     * @param dest
     * @param scale
     */
    void thumbnail(File file, File dest, float scale) throws IOException;

    /**
     * 删除文件
     * 按存储路径定位需要移除的文件。
     *
     * @param fileName
     */
    void delFromStorage(String fileName);

    /**
     * 缓存清除
     * 按临时文件的保留策略清理过期内容。
     */
    void tempClean();

    /**
     * 下载已保存的文件。
     * 按文件标识定位存储内容，提供给下载请求。
     */
    void downLoad(String fileName, OutputStream out);
}
