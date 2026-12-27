package org.pkaq.eva.cache;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.exception.BizAssert;

/**
 * 定义缓存和流水号周期校验使用的业务响应码。
 *
 * @author PKAQ
 */
@Getter
@RequiredArgsConstructor
public enum CacheCodes implements BizAssert {
    SERVER_ERROR_CACHE_PERIOD("流水号重置周期无效，请设为按日、按月或按年重置", "0x00400-00001");

    // 默认提示文案
    private final String msg;

    // 业务响应码
    private final String code;

    // 国际化资源的业务域
    private final String prefix = "cache";
}
