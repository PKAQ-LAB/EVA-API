package org.pkaq.core.util.file;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.pkaq.core.exception.BizAssert;

/**
 * 定义通用文件删除与图片读写工具使用的错误码。
 */
@Getter
@AllArgsConstructor
public enum FileToolCodes implements BizAssert {
    FILEDEL_ERROR("文件删除失败", "0x0500-00004"),
    FILE_SRCORDESTNULL_ERROR("源文件或目标文件缺失", "0x0500-00005"),
    FILE_CANNOT_READPIC("无法读取图片数据，可能不是有效的图像格式", "0x0500-00008");

    // 默认提示文案
    private final String msg;

    // 对外业务响应码
    private final String code;

    // 沿用原国际化前缀，兼容已发布的消息资源
    private final String prefix = "common";
}
