package org.pkaq.eva.core.util.json;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;
import org.pkaq.eva.core.util.date.DatePatterns;
import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.ToStringSerializer;

/**
 * 配置业务工具和会话快照使用的 JSON 映射器，保留已有日期、长整数和请求正文读写规则。
 *
 * @author PKAQ
 */
public class JacksonObjectMapper extends JsonMapper {

    /**
     * 初始化业务映射器。
     * 延续原有属性顺序和宽松输入规则，并应用统一的日期时间与长整数格式。
     */
    public JacksonObjectMapper() {
        super(JsonMapper.builderWithJackson2Defaults()
                .defaultLocale(Locale.CHINA)
                .defaultTimeZone(TimeZone.getDefault())
                .defaultDateFormat(new SimpleDateFormat(DatePatterns.NORM_DATETIME_PATTERN, Locale.CHINA))
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS)
                .enable(JsonReadFeature.ALLOW_BACKSLASH_ESCAPING_ANY_CHARACTER)
                .enable(JsonReadFeature.ALLOW_SINGLE_QUOTES)
                .findAndAddModules()
                .addModule(new JavaTimeModule())
                .addModule(longToStringModule()));
    }

    /**
     * 创建长整数的字符串序列化模块。
     * 业务工具和 Web 响应共享此规则，避免客户端读取长整数时丢失精度。
     */
    public static SimpleModule longToStringModule() {
        SimpleModule module = new SimpleModule("LongToStringModule");
        module.addSerializer(Long.class, ToStringSerializer.instance);
        module.addSerializer(Long.TYPE, ToStringSerializer.instance);
        return module;
    }
}
