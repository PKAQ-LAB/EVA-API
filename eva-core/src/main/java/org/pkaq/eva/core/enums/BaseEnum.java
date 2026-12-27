package org.pkaq.eva.core.enums;

import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.exception.BizException;

/**
 * 自定义美剧映射
 *
 * @author PKAQ
 */
public interface BaseEnum<T> {
    /**
     * 以持久化编码查找枚举值。
     * 遍历枚举常量并比较业务编码，不按声明顺序匹配。
     */
    static <E extends Enum<E> & BaseEnum<T>, T> E of(Class<E> enumClass, Object code) {
        // 没有编码时无需查找枚举
        if (code == null) return null;

        // 逐一匹配声明的枚举值
        for (E e : enumClass.getEnumConstants()) {
            // 统一为文本比较，兼容数字与字符串编码
            if (e.getCode().toString().equals(code.toString())) {
                return e;
            }
        }
        throw new BizException(CommonCodes.SERVER_ERROR_ENUM_UNKNOWN_CODE);
    }

    /**
     * 读取编码。
     * 返回持久化或响应协议使用的稳定编码。
     */
    T getCode();
}
