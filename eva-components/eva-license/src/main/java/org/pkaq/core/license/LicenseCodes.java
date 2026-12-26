package org.pkaq.core.license;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.pkaq.core.exception.BizAssert;

/**
 * 定义许可证安装、更新及有效性校验的响应码。
 */
@Getter
@AllArgsConstructor
public enum LicenseCodes implements BizAssert {
    LICENSE_INSTALLED("License 安装成功", "0010"),
    LICENSE_VERIFIED("License 验证成功", "0011"),
    LICENSE_REFRESH("License 更新成功", "0012"),
    LICENSE_IPMAC_VERIFIED("IP、MAC地址验证通过", "0013"),
    LICENSE_BADIP("IP 地址验证不通过", "4210"),
    LICENSE_BADMAC("MAC 地址验证不通过", "4211"),
    LICENSE_LICENSEHASEXPIRED("证书已经过期", "4213"),
    LICENSE_LICENSEVERIFYFAILED("证书验证失败", "4214");

    // 默认提示文案
    private final String msg;

    // 对外业务响应码
    private final String code;

    // 沿用原国际化前缀，兼容已发布的消息资源
    private final String prefix = "common";
}
