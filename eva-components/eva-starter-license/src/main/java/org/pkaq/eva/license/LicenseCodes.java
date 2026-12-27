package org.pkaq.eva.license;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.pkaq.eva.core.exception.BizAssert;

/**
 * 定义许可证安装、更新及有效性校验的响应码。
 */
@Getter
@AllArgsConstructor
public enum LicenseCodes implements BizAssert {
    LICENSE_INSTALLED("License 安装成功", "0x00600-00001"),
    LICENSE_VERIFIED("License 验证成功", "0x00600-00002"),
    LICENSE_REFRESH("License 更新成功", "0x00600-00003"),
    LICENSE_IPMAC_VERIFIED("IP、MAC地址验证通过", "0x00600-00004"),
    LICENSE_BADIP("IP 地址验证不通过", "0x00600-00005"),
    LICENSE_BADMAC("MAC 地址验证不通过", "0x00600-00006"),
    LICENSE_LICENSEHASEXPIRED("证书已经过期", "0x00600-00007"),
    LICENSE_LICENSEVERIFYFAILED("证书验证失败", "0x00600-00008");

    // 默认提示文案
    private final String msg;

    // 对外业务响应码
    private final String code;

    // 国际化资源的业务域
    private final String prefix = "license";
}
