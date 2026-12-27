package org.pkaq.eva.file.constant;

import lombok.experimental.UtilityClass;

/**
 * 上传临时文件的缓存名称和键前缀。
 */
@UtilityClass
public class UploadConstants {
    // 文件缓存前缀
    public static final String FILE_CACHE_PREFIX = "FILE_TMP_";
    // 文件上传缓存名称
    public static final String CACHE_UPLOADFILES = "uploadfiles";
}
