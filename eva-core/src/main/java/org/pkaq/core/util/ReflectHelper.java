package org.pkaq.core.util;

import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.exception.BizException;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Map;

/**
 * 根据字段声明读写普通对象及集合中的属性。
 * @author PKAQ
 */
@Slf4j
public class ReflectHelper {

    /**
     * 给object对象的fieldName属性赋value值
     * 取得字段访问权后将目标值写入指定实例。
     */
    public static void setValue(Object object, String fieldName, Object value) {
        try {
            Field field = getField(object, fieldName);

            // 定位到可写字段后再开放反射访问
            if (field != null) {
                field.setAccessible(true);
                field.set(object, value);
            }
        } catch (IllegalAccessException e) {
            log.error("将 [ " + object.getClass() + " ] 对象的 [ " + fieldName + " ] 属性值设置成 [ " + value + " ] 时失败");
            throw new BizException("把 [ " + object.getClass() + " ] 对象的 [ " + fieldName + " ] 属性值设置成 [ " + value + " ] 失败");
        }
    }

    /**
     * 返回object对象的fieldName属性对象
     * 按属性名在目标类型上查找可读取的字段。
     */
    public static Field getField(Object object, String fieldName) {
        Field field = null;
        try {
            field = object.getClass().getDeclaredField(fieldName);
        } catch (NoSuchFieldException e) {
            try {
                field = object.getClass().getSuperclass().getDeclaredField(fieldName);
            } catch (NoSuchFieldException e1) {
                log.error(object + "对象没有" + fieldName + "属性");
                throw new BizException(object + "对象没有" + fieldName + "属性");
            }
        }
        return field;
    }

    /**
     * 把object.fieldName属性设置空
     * 根据输入是集合、映射还是普通对象选择清除方式。
     */
    public static void setNull(Object object, String fieldName) {
        //三次判断
        //fieldName是object对象的集合/数组属性
        if (object.getClass().isArray() || object instanceof Collection) {
            // 对每个集合元素应用字段清理
            for (Object obj : (Collection) object) {
                setValue(obj, fieldName, null);
            }
        }
        //fieldName是object对象的map属性
        // 映射结构使用键而非反射字段定位
        else if (object instanceof Map) {
            //判断是否是map集合
            Map map = (Map) object;
            map.put(fieldName, null);
        } else {
            //fieldName是object对象的一个普通属性
            setValue(object, fieldName, null);
        }
    }
}
