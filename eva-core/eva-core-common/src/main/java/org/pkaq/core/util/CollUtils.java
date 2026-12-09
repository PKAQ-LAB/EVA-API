package org.pkaq.core.util;

import org.springframework.lang.Nullable;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 集合类工具类
 *
 * @author from org.spring
 */
public class CollUtils {
    /**
     * 判断是否为空。
     * 将空引用和不含元素的输入视为空。
     */
    public static boolean isEmpty(@Nullable Collection<?> collection) {
        return CollectionUtils.isEmpty(collection);
    }

    /**
     * 判断是否为空。
     * 将空引用和不含元素的输入视为空。
     */
    public static boolean isEmpty(@Nullable Map<?, ?> map) {
        return CollectionUtils.isEmpty(map);
    }

    /**
     * 判断集合是否有元素。
     * 排除空引用和未包含任何条目的集合。
     */
    public static boolean isNotEmpty(@Nullable Collection<?> collection) {
        return !CollectionUtils.isEmpty(collection);
    }

    /**
     * 读取字段值集合。
     * 按给定属性名收集各元素对应的字段值。
     */
    public static <T> List<Object> getFieldValues(Collection<T> list, String fieldName) {
        // 没有输入项时不进行反射
        if (list == null || list.isEmpty()) return List.of();
        List<Object> result = new ArrayList<>();

        // 逐个提取集合元素的指定属性
        for (T item : list) {
            // 跳过无法读取属性的空元素
            if (item == null) continue;
            try {
                var field = item.getClass().getDeclaredField(fieldName);
                field.setAccessible(true);
                result.add(field.get(item));
            } catch (Exception e) {
                // 忽略不存在字段
            }
        }
        return result;
    }

    /**
     * 按分隔符拼接元素。
     * 逐项转换coll、delimiter中的记录，汇总后返回。
     */
    public static String join(Collection<?> coll, String delimiter) {
        // 空集合不产生分隔符
        if (coll == null || coll.isEmpty()) {
            return "";
        }
        return coll.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(delimiter));
    }
}
