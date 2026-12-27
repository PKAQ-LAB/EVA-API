package org.pkaq.eva.core.constant;

import lombok.experimental.UtilityClass;

/**
 * 通用记录、分页和业务缓存常量。
 */
@UtilityClass
public class CommonConstant {
    // 有效记录标识
    public static final String EFFECTIVE_RECORD = "0000";
    // 默认分页条数
    Integer PAGE_SIZE = 10;
    // 重复提交缓存名称
    public static final String CACHE_REPEATSUBMIT = "repeatsubmit";
    // 通用业务数据缓存名称
    public static final String CACHE_BIZDATA = "bizdata";
    // 未知值占位符
    public static final String UNKNOWN = "unknown";
}
