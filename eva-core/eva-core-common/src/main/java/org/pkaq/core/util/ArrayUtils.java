package org.pkaq.core.util;

/**
 * 提供数组的成员检查与合并操作。
 * @author apache.common-lang3
 */
public class ArrayUtils {
    /**
     * 判断数组是否含有指定元素。
     * 按元素相等性检查输入数组，无需构建额外索引。
     */
    public static boolean contains(final Object[] array, final Object objectToFind) {
        return org.apache.commons.lang3.ArrayUtils.contains(array, objectToFind);
    }

    /**
     * 判断是否为空。
     * 将空引用和不含元素的输入视为空。
     */
    public static boolean isEmpty(final Object[] array) {
        return org.apache.commons.lang3.ArrayUtils.isEmpty(array);
    }

    /**
     * 判断数组是否有元素。
     * 排除空引用和长度为零的数组。
     */
    public static <T> boolean isNotEmpty(final T[] array) {
        return !isEmpty(array);
    }

    /**
     * 为数组追加元素。
     * 返回包含原始元素及追加项的新数组。
     */
    public static <T> T[] add(final T[] array, final T element) {
        return org.apache.commons.lang3.ArrayUtils.add(array, element);
    }

    /**
     * 合并输入数组。
     * 保持各输入数组内部的元素顺序。
     */
    public static <T> T[] addAll(final T[] array1, @SuppressWarnings("unchecked") final T... array2) {
        return org.apache.commons.lang3.ArrayUtils.addAll(array1, array2);
    }
}
