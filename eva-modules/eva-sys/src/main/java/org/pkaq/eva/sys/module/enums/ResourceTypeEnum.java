package org.pkaq.eva.sys.module.enums;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 模块资源类型。
 *
 * @author PKAQ
 */
@Getter
@RequiredArgsConstructor
public enum ResourceTypeEnum {

    ALL("*"),
    GET("GET"),
    POST("POST"),
    PUT("PUT"),
    DELETE("DELETE"),
    PATCH("PATCH"),
    BUTTON("BUTTON"),
    OPERATE("OPERATE");

    // 模块资源类型编码
    private final String code;

    /**
     * 核实资源类型编码。
     * 排除空白值后忽略大小写匹配已定义类型。
     */
    public static boolean exists(String code) {
        // 空编码不能匹配任何资源类型
        if (code == null || code.isBlank()) {
            return false;
        }
        return Arrays.stream(values()).anyMatch(item -> item.code.equalsIgnoreCase(code.trim()));
    }

    /**
     * 统一资源类型编码。
     * 按已有枚举定义处理输入，避免不同写法重复存储。
     */
    public static String normalize(String code) {
        // 未指定资源类型时默认匹配全部方法
        if (code == null || code.isBlank()) {
            return ALL.code;
        }
        String value = code.trim().toUpperCase();
        return exists(value) ? value : code.trim();
    }
}
