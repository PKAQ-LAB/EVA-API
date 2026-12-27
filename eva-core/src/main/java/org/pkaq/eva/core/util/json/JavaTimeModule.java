package org.pkaq.eva.core.util.json;

import java.time.LocalDateTime;
import org.pkaq.eva.core.util.date.DatePatterns;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ext.javatime.deser.LocalDateTimeDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * 统一业务与 Web 的本地日期时间格式，兼容旧会话中的 ISO 时间。
 *
 * @author PKAQ
 */
public class JavaTimeModule extends SimpleModule {

    /**
     * 注册本地日期时间读写规则。
     * 默认按秒输出，日期和单独的时间继续使用 Jackson 内置规则。
     */
    public JavaTimeModule() {
        super("EvaJavaTimeModule");
        addDeserializer(LocalDateTime.class, new BusinessDateTimeDeserializer());
        addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(DatePatterns.NORM_DATETIME_FORMATTER));
    }

    /**
     * 兼容空格和 ISO 分隔符，沿用 Jackson 的日期校验与字段级格式定制。
     */
    private static final class BusinessDateTimeDeserializer extends LocalDateTimeDeserializer {
        /**
         * 解析默认格式的日期时间。
         * 仅将日期后的空格转换为 ISO 分隔符，保留旧值中的小数秒。
         */
        @Override
        protected LocalDateTime _fromString(JsonParser parser, DeserializationContext context, String value) {
            String text = value.trim();

            // 只有标准日期后的空格才是业务格式的分隔符
            if (text.length() > 10 && text.charAt(10) == ' ') {
                text = text.substring(0, 10) + 'T' + text.substring(11);
            }
            return super._fromString(parser, context, text);
        }
    }
}
