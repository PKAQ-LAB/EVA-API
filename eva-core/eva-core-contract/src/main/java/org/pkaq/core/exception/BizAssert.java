package org.pkaq.core.exception;


import org.pkaq.core.codes.BizCode;

import java.util.Collection;

/**
 * @author PKAQ
 */

/**
 * 业务验证。
 */
public interface BizAssert extends BizCode {
    /**
     * 断言异常
     * 将当前业务错误及调用参数传给指定的异常构造逻辑。
     */
    default void newException(Object... args) {
        throw new BizException(this, args);
    }

    /**
     * 抛出指定异常
     * 将当前业务错误及调用参数传给指定的异常构造逻辑。
     */
    default void newException(Throwable t) {
        throw new BizException(this, t);
    }

    /**
     * 抛出指定异常
     * 将当前业务错误及调用参数传给指定的异常构造逻辑。
     */
    default void newException(Throwable t, Object... args) {
        throw new BizException(this, t, args);
    }

    /**
     * <p>断言对象<code>obj</code>非空。如果对象<code>obj</code>为空，则抛出异常
     * 根据参数类型检查集合元素或字符内容，空值按业务规则报错。
     *
     * @param obj 待判断对象
     */
    default void assertNotBlank(Object obj) {
        // 对集合参数检查是否缺少元素
        if (obj instanceof Collection && (null == obj || ((Collection<?>) obj).size() == 0)) {
            newException(obj);
        }

        // 对字符参数检查是否缺少有效内容
        if (obj instanceof CharSequence && (null == obj || ((CharSequence) obj).length() == 0)) {
            newException(obj);
        }
    }

    /**
     * <p>断言对象<code>obj</code>非空。如果对象<code>obj</code>为空，则抛出异常
     * 校验失败时抛出当前业务码对应的异常。
     *
     * @param obj 待判断对象
     */
    default void assertNotNull(Object obj) {
        // 缺少必填对象时抛出当前业务异常
        if (obj == null) {
            newException();
        }
    }

    /**
     * <p>断言对象<code>obj</code>非空。如果对象<code>obj</code>为空，则抛出异常
     * <p>异常信息<code>message</code>支持传递参数方式，避免在判断之前进行字符串拼接操作
     *
     * @param obj  待判断对象
     * @param args message占位符对应的参数列表
     */
    default void assertNotNull(Object obj, Object... args) {
        // 必填对象缺失时补入格式化参数再抛出业务错误
        if (obj == null) {
            newException(args);
        }
    }

    /**
     * 校验对象并指定失败异常类型。
     * 输入为空时使用指定的异常类型和消息参数。
     *
     * @param obj
     * @param t
     * @param args
     *
     */
    default void assertNotNullException(Object obj, Throwable t, Object... args) {
        // 对象为空时按调用方指定的异常类型报告错误
        if (obj == null) {
            newException(t, args);
        }
    }

}
