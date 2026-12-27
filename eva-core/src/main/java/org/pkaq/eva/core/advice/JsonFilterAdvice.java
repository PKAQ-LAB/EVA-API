package org.pkaq.eva.core.advice;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.pkaq.eva.core.annotation.JsonFilter;
import org.springframework.stereotype.Component;

/**
 * 序列化对象时过滤某些属性
 *
 * @author PKAQ
 */
@Aspect
@Component
@Slf4j
public class JsonFilterAdvice {
    /**
     * 定义切入点
     * 用注解定位需要过滤响应字段的方法，实际处理由环绕通知执行。
     */
    @Pointcut("@annotation(org.pkaq.eva.core.annotation.JsonFilter)")
    public void annotation() {
    }

    /**
     * 以jsonFilter注解为切入点切入方法，序列化对象时过滤某些属性
     * 先取得实际方法的返回值，再按注解排除不应输出的属性。
     *
     * @param pjp
     * @return
     * @throws Throwable
     */
    @Around("annotation()")
    public Object doBasicProfiling(ProceedingJoinPoint pjp) throws Throwable {
        //得到Controller层返回的对象
        Object retVal = pjp.proceed();

        //得到方法上的注解
        Class clazzz = pjp.getTarget().getClass();
        Method mm = clazzz.getDeclaredMethod(pjp.getSignature().getName(), pjp.getArgs().getClass());
        JsonFilter jsonFilter = mm.getAnnotation(JsonFilter.class);

        // 没有排除规则时不做字段过滤
        if (jsonFilter == null || jsonFilter.exclude().length < 1) {
            return null;
        } else {
            //操作对象，使得注解里对应的属性值为空
            nullVlueFeild(retVal, jsonFilter.exclude());
        }
        return retVal;
    }

    /**
     * 把对象的属性置空
     *
     * @param returnValue
     * @param values
     * @throws NoSuchFieldException
     * @throws IllegalAccessException
     */

    /**
     * 清除指定路径上的属性值。
     * 拆分以点分隔的路径，沿父级对象找到目标字段。
     */
    private void nullVlueFeild(Object returnValue, String[] values) throws NoSuchFieldException, IllegalAccessException {
        // 依次解析需要从返回值中移除的属性路径
        for (String value : values) {
            //根据.号分级
            String[] splitValue = value.split("\\.");

            // 单段路径直接定位当前对象的属性
            if (splitValue.length == 1) {
                //顶层属性,直接设置属性值为空
                setNull(returnValue, value);
                continue;
            }
            //表示上一层的属性对象的值
            Object fatherObj = returnValue;
            //表示当前循环的属性对象的值
            Object object;

            // 沿属性链向下查找末级字段的宿主对象
            for (int i = 0; i < splitValue.length - 1; i++) {

                //得到当前对象的当前属性的值
                String param = splitValue[i];
                Field field = null;
                try {
                    field = fatherObj.getClass().getDeclaredField(param);
                } catch (NoSuchFieldException e) {
                    field = fatherObj.getClass().getSuperclass().getDeclaredField(param);
                }

                // 跳过无法解析的字段
                if (field == null) {
                    continue;
                }
                field.setAccessible(true);
                object = field.get(fatherObj);


                //如果是最后一个对象 即最后一个点之前的属性值 c（a.b.c.d）,直接设置值
                if (splitValue.length - 2 == i) {
                    setNull(object, splitValue[i + 1]);
                }

                //得到当前循环的子集的所有下层子集
                int begin = value.indexOf(".", i + 1);
                String[] sValue = {value.substring(begin + 1, value.length())};

                //判断是否是数组/集合
                if (object.getClass().isArray() || object instanceof Collection) {
                    // 对集合成员应用相同的字段排除规则
                    for (Object obj : (Collection) object) {
                        //把当前属性的对象和所有下层子集传到方法中
                        nullVlueFeild(obj, sValue);
                    }
                    break;
                }
                // 映射结构按键定位待清除的值
                else if (object instanceof Map) {
                    //判断是否是map集合
                    Map map = (Map) object;
                    //map对象点之后即map的key 第二个点即该key对应的value里的属性
                    String last = sValue[0];
                    last = last.substring(last.indexOf(".") + 1, last.length());
                    sValue[0] = last;
                    nullVlueFeild(map.get(splitValue[i + 1]), sValue);
                    break;
                }
                //下一级的父对象为当前这一级
                fatherObj = object;
            }
        }
    }

    /**
     * 根据对象类型把该对象的value置位空
     * 按容器类型选择逐项清除、按键清除或反射写入。
     *
     * @param object
     * @param value
     * @throws NoSuchFieldException
     * @throws IllegalAccessException
     */
    public void setNull(Object object, String value) throws NoSuchFieldException, IllegalAccessException {
        //判断是否是数组/集合
        if (object.getClass().isArray() || object instanceof Collection) {
            // 对每个成员清除指定的属性
            for (Object obj : (Collection) object) {
                nul(obj, value);
            }
        }
        // 映射值按目标键清除
        else if (object instanceof Map) {
            //判断是否是map集合
            Map map = (Map) object;
            map.put(value, null);
        } else {
            //javabean
            nul(object, value);
        }
    }

    /**
     * 把object的value属性置位空
     * 按字段名查找声明，必要时继续检查父类。
     *
     * @param object
     * @param value
     * @throws NoSuchFieldException
     * @throws IllegalAccessException
     */
    public void nul(Object object, String value) throws NoSuchFieldException, IllegalAccessException {
        Field field = null;

        // 逐条处理需要清理的集合成员
        for (Object obj : (Collection) object) {
            try {
                field = obj.getClass().getDeclaredField(value);
            } catch (NoSuchFieldException e) {
                field = obj.getClass().getSuperclass().getDeclaredField(value);
            }
            field.setAccessible(true);
            field.set(obj, null);

        }
    }

}

 