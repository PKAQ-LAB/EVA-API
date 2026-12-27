package org.pkaq.eva.core.enums;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 定义逻辑删除标记，区分有效记录和已删除记录。
 * @author PKAQ
 */
@Getter
@AllArgsConstructor
public enum DelEnumm implements BaseEnum<Integer> {
    // 未删除
    UN_DELETED(0);

    // 逻辑删除状态码
    @JsonValue
    private final Integer code;

    /**
     * 初始化删除枚举。
     * 通过构造参数设置code，供实例后续使用。
     */
    DelEnumm(int code) {
        this.code = code;
    }
}
