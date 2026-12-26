package org.pkaq.core.util.bcrypt;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.pkaq.core.exception.BizAssert;

/**
 * 定义 BCrypt 工具校验参数、盐值格式和计算轮次时使用的错误码。
 */
@Getter
@AllArgsConstructor
public enum BCryptCodes implements BizAssert {
    SERVER_ERROR_BCR_LEN("服务器发生错误,请联系管理员", "0x000-00006"),
    SERVER_ERROR_BCR_MAX("服务器发生错误,请联系管理员", "0x000-00007"),
    SERVER_ERROR_BCR_BNOR("服务器发生错误,请联系管理员", "0x000-00008"),
    SERVER_ERROR_BCR_BSL("服务器发生错误,请联系管理员", "0x000-00009"),
    SERVER_ERROR_BCR_ISV("服务器发生错误,请联系管理员", "0x000-00010"),
    SERVER_ERROR_BCR_ISR("服务器发生错误,请联系管理员", "0x000-00011"),
    SERVER_ERROR_BCR_MSR("服务器发生错误,请联系管理员", "0x000-00012"),
    SERVER_ERROR_BCR_REM("服务器发生错误,请联系管理员", "0x000-00013"),
    SERVER_ERROR_BCR_LREM("服务器发生错误,请联系管理员", "0x000-00014");

    // 默认提示文案
    private final String msg;

    // 对外业务响应码
    private final String code;

    // 沿用原国际化前缀，兼容已发布的消息资源
    private final String prefix = "common";
}
