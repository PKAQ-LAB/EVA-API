package org.pkaq.eva.core.annotation;

import java.lang.annotation.*;

/**
 * @author PKAQ
 */ // 作用到方法上
/**
 * 标记需要防止重复提交的业务方法，由请求拦截逻辑判断是否重复执行。
 */
@Target(ElementType.METHOD)
// 运行时有效
@Retention(RetentionPolicy.RUNTIME)
@Inherited
public @interface NoRepeatSubmit {

}
