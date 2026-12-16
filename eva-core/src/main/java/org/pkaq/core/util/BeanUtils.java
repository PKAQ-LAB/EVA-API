package org.pkaq.core.util;

/**
 * 在对象之间复制匹配的属性。
 * @author spring.utils
 */
public class BeanUtils {
    /**
     * 复制对象属性。
     * 将来源对象与目标对象之间可写的同名属性逐一映射。
     */
    public static void copyProperties(Object source, Object target, String... ignoreProperties) {
        org.springframework.beans.BeanUtils.copyProperties(source, target, ignoreProperties);
    }
}
