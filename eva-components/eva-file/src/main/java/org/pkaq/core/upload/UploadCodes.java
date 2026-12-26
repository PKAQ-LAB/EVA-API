package org.pkaq.core.upload;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.pkaq.core.exception.BizAssert;

/**
 * 定义文件上传时校验文件名、格式、大小以及读写文件的错误码。
 */
@Getter
@AllArgsConstructor
public enum UploadCodes implements BizAssert {
    FILEIO_ERROR("文件读取时发生错误", "0x0500-00001"),
    FILENAME_ERROR("文件名称错误", "0x0500-00002"),
    FILESAVE_ERROR("文件保存失败", "0x0500-00003"),
    FILETYPE_NOT_SUPPORTED("不支持的文件格式", "0x0500-00006"),
    FILE_SIZE_EXCEEDS_LIMIT("文件大小超出限制", "0x0500-00007");

    // 默认提示文案
    private final String msg;

    // 对外业务响应码
    private final String code;

    // 沿用原国际化前缀，兼容已发布的消息资源
    private final String prefix = "common";
}
