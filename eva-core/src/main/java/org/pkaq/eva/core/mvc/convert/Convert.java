package org.pkaq.eva.core.mvc.convert;

import jakarta.annotation.PostConstruct;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.mvc.bo.Bo;
import org.pkaq.eva.core.mvc.entity.Entity;
import org.pkaq.eva.core.mvc.vo.Vo;

/**
 * 自动扫描实现类的所有实现方法
 *
 * @author PKAQ
 */
public abstract class Convert {
    // 缓存 Bo 类型到 fromBo 方法的映射
    private final Map<Class<?>, Method> convertMap = new HashMap<>();

    /**
     * 建立对象转换方法索引。
     * 按单参数转换方法接受的类型登记映射入口。
     */
    @PostConstruct
    private void init() {
        // 扫描当前子类所有 public 方法
        for (Method method : this.getClass().getMethods()) {
            // 仅单参数方法可作为对象转换入口
            if (method.getParameterCount() != 1) continue;

            Class<?> paramType = method.getParameterTypes()[0];

            // ✅ 只注册 Bo、Vo、Entity 类型的实现类/ 跳过非核心模型类型
            if (!Bo.class.isAssignableFrom(paramType)
                    && !Entity.class.isAssignableFrom(paramType)
                    && !Vo.class.isAssignableFrom(paramType)) {
                continue;
            }

            convertMap.put(paramType, method);
        }
    }

    /**
     * 把业务入参转换为实体。
     * 将输入参数映射为持久化对象。
     */
    @SuppressWarnings("unchecked")
    public <R> R fromBo(Bo bo) {
        return this.convert(bo);
    }

    /**
     * 转换为视图。
     * 将内部对象映射为可返回给调用方的视图。
     */
    @SuppressWarnings("unchecked")
    public <R> R toVo(Entity entity) {
        return this.convert(entity);
    }

    /**
     * 调用与源对象匹配的转换方法。
     * 先查找实际类型，再核对父类型兼容性，缺少映射时报告业务错误。
     */
    private <R> R convert(Object param) {
        // 空对象无需查找转换器
        if (param == null) return null;

        Method method = convertMap.get(param.getClass());

        // 未精确命中时继续按类型兼容性查找
        if (method == null) {
            // 可选：支持父类或接口多态匹配
            method = convertMap.entrySet().stream()
                    .filter(e -> e.getKey().isAssignableFrom(param.getClass()))
                    .map(Map.Entry::getValue)
                    .findFirst().orElse(null);
        }

        // 找不到适用映射时明确报告转换错误
        if (method == null) throw new BizException(CommonCodes.SERVER_ERROR_CONVERT);

        try {
            return (R) method.invoke(this, param);
        } catch (Exception e) {
            throw new BizException(CommonCodes.SERVER_ERROR_CONVERT);
        }
    }

}