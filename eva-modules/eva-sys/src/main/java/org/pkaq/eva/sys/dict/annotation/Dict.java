package org.pkaq.eva.sys.dict.annotation;

import com.fasterxml.jackson.annotation.JacksonAnnotationsInside;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.pkaq.eva.sys.config.JacksonCodeSerializer;
import tools.jackson.databind.annotation.JsonSerialize;

/**
 * 用以字典值转换的注解
 *
 * @author PKAQ
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@JacksonAnnotationsInside
@JsonSerialize(using = JacksonCodeSerializer.class)
public @interface Dict {
    /**
     * 指定字段对应的字典类型编码。
     * 仅在编码非空时翻译字符串字段，其余情况按字段原类型输出。
     */
    String value() default "";
}

