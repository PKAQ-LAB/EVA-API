package org.pkaq.eva.core.util.collection;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.pkaq.eva.core.util.reflect.ReflectUtils;
import org.springframework.util.CollectionUtils;
import org.springframework.util.ReflectionUtils;

/**
 * 提取集合中的继承字段并按显示顺序拼接内容。
 */
public class CollUtils {
    /**
     * 读取字段值集合。
     * 按给定属性名收集各元素对应的字段值。
     */
    public static <T> List<Object> getFieldValues(Collection<T> list, String fieldName) {
        // 输入无元素或未指定字段时没有可提取的值
        if (CollectionUtils.isEmpty(list) || null == fieldName || fieldName.isEmpty()) {
            return List.of();
        }
        List<Object> result = new ArrayList<>(list.size());
        Map<Class<?>, Optional<Field>> fields = new HashMap<>();

        // 每批按实际类型查找一次，缺少字段的类型也缓存，避免逐项反射
        for (T item : list) {
            // 空元素不参与取值
            if (null == item) {
                continue;
            }
            Optional<Field> field = fields.computeIfAbsent(item.getClass(), type ->
                    Optional.ofNullable(ReflectUtils.getField(type, fieldName)).filter(Field::trySetAccessible));

            // 跳过不可读字段，但已存在字段的空值保留在原位置
            if (field.isPresent()) {
                result.add(ReflectionUtils.getField(field.get(), item));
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
