package org.pkaq.eva.core.util.file;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.pkaq.eva.core.exception.BizAssert;

/**
 * 定义通用文件删除与图片读写工具使用的错误码。
 */
@Getter
@AllArgsConstructor
public enum FileToolCodes implements BizAssert {
    FILEDEL_ERROR("文件删除失败", "0x00108-00001"),
    FILE_SRCORDESTNULL_ERROR("源文件或目标文件缺失", "0x00108-00002"),
    FILE_CANNOT_READPIC("无法读取图片数据，可能不是有效的图像格式", "0x00108-00003");

    // 默认提示文案
    private final String msg;

    // 对外业务响应码
    private final String code;

    // 国际化资源的业务域
    private final String prefix = "file";
}
