package org.pkaq.eva.core.enums;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 定义记录的可用、锁定及只读状态。
 * @author PKAQ
 */
@Getter
@AllArgsConstructor
public enum FrozenEnumm implements BaseEnum<Integer> {
    // 已锁定
    FROZEN(1),
    // 正常
    UN_FROZEN(0),
    // 只读
    READ_ONLY(9999);

    // 冻结或只读状态码
    @JsonValue
    private final Integer code;

    /**
     * 初始化冻结枚举。
     * 通过构造参数设置code，供实例后续使用。
     */
    FrozenEnumm(int code) {
        this.code = code;
    }
}
