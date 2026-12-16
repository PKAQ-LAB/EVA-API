package org.pkaq.core.util;

/**
 * 统一判断对象是否为空。
 */
public class ObjectUtils {
    /**
     * 判断是否为空值。
     * 以 object 的当前值作为判断依据。
     */
    public static boolean isNull(final Object object) {
        return null == object || object.equals(null);
    }
}
