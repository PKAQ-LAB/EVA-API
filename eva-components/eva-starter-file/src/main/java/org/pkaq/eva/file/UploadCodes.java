package org.pkaq.eva.file;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.pkaq.eva.core.exception.BizAssert;

/**
 * 定义文件上传时校验文件名、格式、大小以及读写文件的错误码。
 */
@Getter
@AllArgsConstructor
public enum UploadCodes implements BizAssert {
    FILEIO_ERROR("文件读取时发生错误", "0x00500-00001"),
    FILENAME_ERROR("文件名称错误", "0x00500-00002"),
    FILESAVE_ERROR("文件保存失败", "0x00500-00003"),
    FILETYPE_NOT_SUPPORTED("不支持的文件格式", "0x00500-00004"),
    FILE_SIZE_EXCEEDS_LIMIT("文件大小超出限制", "0x00500-00005");

    // 默认提示文案
    private final String msg;

    // 对外业务响应码
    private final String code;

    // 国际化资源的业务域
    private final String prefix = "upload";
}
