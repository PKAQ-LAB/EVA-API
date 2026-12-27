package org.pkaq.eva.core.util.reflect;

import java.lang.reflect.Field;
import org.springframework.util.ReflectionUtils;

/**
 * 反射工具类
 */
public final class ReflectUtils {

    /**
     * 初始化反射工具。
     * 限制外部实例化，调用方通过静态入口使用这些能力。
     */
    private ReflectUtils() {
    }

    /**
     * 获取对象指定字段的值（支持私有字段）
     * 在反射访问前检查目标对象和字段是否存在。
     *
     * @param obj       对象实例
     * @param fieldName 字段名
     * @return 字段值；如果获取失败则返回 null
     */
    public static Object getFieldValue(Object obj, String fieldName) {
        // 反射查找前检查对象和字段名
        if (obj == null || fieldName == null || fieldName.isEmpty()) {
            return null;
        }
        try {
            Field field = getField(obj.getClass(), fieldName);

            // 目标属性不存在时保持空值语义
            if (null == field || !field.trySetAccessible()) {
                return null;
            }
            return field.get(obj);
        } catch (IllegalAccessException | SecurityException ex) {
            return null;
        }
    }

    /**
     * 递归查找字段（包含父类字段）
     * 按继承关系向上查找，直到命中或到达基础类型。
     */
    public static Field getField(Class<?> clazz, String fieldName) {
        // 缺失类型或字段名时不发起查找
        if (null == clazz || null == fieldName || fieldName.isEmpty()) {
            return null;
        }
        return ReflectionUtils.findField(clazz, fieldName);
    }
}
