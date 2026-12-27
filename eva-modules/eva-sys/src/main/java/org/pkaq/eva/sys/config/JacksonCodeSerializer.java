package org.pkaq.eva.sys.config;

import java.util.Objects;
import lombok.NoArgsConstructor;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.core.util.SpringUtils;
import org.pkaq.eva.sys.dict.annotation.Dict;
import org.pkaq.eva.sys.dict.service.IDictService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * 为带有 {@link Dict} 的字符串字段翻译字典编码。
 * 按本次序列化绑定的用户查询字典，不在序列化器中缓存用户或翻译结果。
 *
 * @author PKAQ
 */
@NoArgsConstructor
public class JacksonCodeSerializer extends ValueSerializer<String> {

    // 字典来源不可用时记录回退情况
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
    public void serialize(String value, JsonGenerator gen, SerializationContext context) {
        // 字典值为空或没有登录上下文时直接输出原值
        if (!StringUtils.hasText(value) || UserContext.currentOrNull() == null) {
            gen.writeString(value);
            return;
        }

        String translated = value;
        try {
            IDictService dictService = SpringUtils.getBean(IDictService.class);

            // 字典服务可用且指定了字典编码时才翻译
            if (dictService != null && StringUtils.hasText(codeKey)) {
                translated = dictService.queryDict(codeKey).getOrDefault(value, value);
            }
        } catch (Exception exception) {
            log.debug("字典翻译来源不可用，保留原码");
        }
        gen.writeString(translated);
    }

    /**
     * 根据字段注解动态创建带上下文信息的序列化器实例。
     * 根据字段类型和字典注解确定本次使用的映射。
     */
    @Override
    public ValueSerializer<?> createContextual(SerializationContext context, BeanProperty property) {
        // 缺少字段上下文时使用默认空值序列化方式
        if (property == null) {
            return context.findNullValueSerializer(null);
        }

        // 非文本字段交给自身类型的序列化器
        if (!Objects.equals(property.getType().getRawClass(), String.class)) {
            return context.findPrimaryPropertySerializer(property.getType(), property);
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

        return context.findPrimaryPropertySerializer(property.getType(), property);
    }
}
