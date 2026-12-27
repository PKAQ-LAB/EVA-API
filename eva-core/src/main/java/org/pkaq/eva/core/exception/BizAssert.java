package org.pkaq.eva.core.exception;

import java.util.Collection;
import org.pkaq.eva.core.codes.BizCode;
import org.springframework.util.ObjectUtils;
import org.springframework.util.StringUtils;

/**
 * 为模块业务码提供必填校验和直接抛出业务异常的入口。
 * 校验失败时沿用当前业务码，区分对外消息参数和服务端异常原因。
 *
 * @author PKAQ
 */
public interface BizAssert extends BizCode {
    /**
     * 立即抛出业务异常。
     * 单个参数也按消息占位符处理，不作为响应数据。
     */
    default void newException(Object... args) {
        throw new BizException(this, args);
    }

    /**
     * 抛出带原始原因的业务异常。
     * 显式传入空参数数组，避免匹配旧版的业务数据构造器。
     */
    default void newException(Throwable cause) {
        throw new BizException(this, cause, new Object[0]);
    }

    /**
     * 抛出带原始原因和消息参数的业务异常。
     * 原因仅用于服务端追踪，消息只使用业务参数格式化。
     */
    default void newException(Throwable cause, Object... args) {
        throw new BizException(this, cause, args);
    }

    /**
     * 校验必填文本，兼容原有集合校验。
     * 文本必须包含非空白字符，其他值按容器或引用的非空规则处理。
     */
    default void assertNotBlank(Object value) {
        // 空字符串和空集合沿用原来的格式化参数。
        if (value instanceof Collection<?> items && items.isEmpty()
                || value instanceof CharSequence text && text.isEmpty()) {
            newException(value);
        }

        // 补齐空引用、纯空白和其他空容器的判断。
        if (value instanceof CharSequence text ? !StringUtils.hasText(text) : ObjectUtils.isEmpty(value)) {
            newException();
        }
    }

    /**
     * 校验必填对象。
     * 只判断引用是否存在，允许空文本和空集合。
     */
    default void assertNotNull(Object value) {
        // 缺少必填对象时抛出当前业务异常。
        if (null == value) {
            newException();
        }
    }

    /**
     * 校验对象并指定消息参数。
     * 对象缺失时用调用方提供的参数补全提示。
     */
    default void assertNotNull(Object value, Object... args) {
        // 缺少必填对象时补入格式化参数。
        if (null == value) {
            newException(args);
        }
    }

    /**
     * 校验对象并保留失败原因。
     * 对象缺失时同时记录原始异常和业务消息参数。
     */
    default void assertNotNullException(Object value, Throwable cause, Object... args) {
        // 仅在未取得业务对象时报告异常。
        if (null == value) {
            newException(cause, args);
        }
    }
}
