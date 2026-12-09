package org.pkaq.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.ContextualSerializer;
import lombok.NoArgsConstructor;
import org.pkaq.core.util.SpringUtils;
import org.pkaq.sys.dict.annotation.Dict;
import org.pkaq.sys.dict.service.IDictService;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.Objects;

/**
 * 自定义 Jackson 序列化器，用于在 JSON 序列化时根据 @Code 注解对字段值进行字典翻译。
 * 示例：
 * public class User {
 *
 * @author PKAQ
 * {@code @Code("user_type")}
 * private String type; // 如 "1" -> "管理员"
 * }
 */
@NoArgsConstructor
public class JacksonCodeSerializer extends JsonSerializer<String> implements ContextualSerializer {

    private static final Logger log = LoggerFactory.getLogger(JacksonCodeSerializer.class);

    // 字典类型编码
    private String codeKey;

    /**
     * 绑定字段的字典类型。
     * 保存本次序列化所需的字典编码。
     */
    public JacksonCodeSerializer(String codeKey) {
        this.codeKey = codeKey;
    }

    /**
     * 实际执行序列化的方法，若存在字典配置，则替换为字典值。
     * 在有效用户上下文中查找字典映射，无法转换时保留原值。
     */
    @Override
    public void serialize(String value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        // 字典值为空或没有登录上下文时直接输出原值
        if (!StringUtils.hasText(value) || ThreadUserHelper.getCurrentUserOrNull() == null) {
            gen.writeString(value);
            return;
        }

        try {
            IDictService dictService = SpringUtils.getBean(IDictService.class);

            // 字典服务可用且指定了字典编码时才翻译
            if (dictService != null && StringUtils.hasText(codeKey)) {
                String translated = dictService.queryDict(codeKey).getOrDefault(value, value);
                gen.writeString(translated);
            } else {
                gen.writeString(value);
            }
        } catch (Exception exception) {
            log.debug("字典翻译来源不可用，保留原码");
            gen.writeString(value);
        }
    }

    /**
     * 根据字段注解动态创建带上下文信息的序列化器实例。
     * 根据字段类型和字典注解确定本次使用的映射。
     */
    @Override
    public JsonSerializer<?> createContextual(SerializerProvider prov, BeanProperty property)
            throws JsonMappingException {
        // 缺少字段上下文时使用默认空值序列化方式
        if (property == null) {
            // 根据需要返回默认序列化器
            return prov.findNullValueSerializer(null);
        }

        // 非文本字段交给自身类型的序列化器
        if (!Objects.equals(property.getType().getRawClass(), String.class)) {
            return prov.findValueSerializer(property.getType(), property);
        }

        Dict annotation = property.getAnnotation(Dict.class);

        // 字段未声明翻译规则时查找上下文注解
        if (annotation == null) {
            annotation = property.getContextAnnotation(Dict.class);
        }

        // 根据非空字典编码创建字段专用的翻译器
        if (annotation != null && StringUtils.hasText(annotation.value())) {
            return new JacksonCodeSerializer(annotation.value());
        }

        return prov.findValueSerializer(property.getType(), property);
    }
}
