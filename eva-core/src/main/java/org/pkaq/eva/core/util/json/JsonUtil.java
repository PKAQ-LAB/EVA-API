package org.pkaq.eva.core.util.json;

import java.io.InputStream;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.core.exception.Exceptions;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Jackson工具类
 *
 * @author Chill
 */
@Slf4j
public class JsonUtil {
    private static final ObjectMapper objectMapper = new JacksonObjectMapper();

    /**
     * 标准化 JSON 请求体
     * 移除 \r\n 和所有格式化
     */
    public static String normalizeJsonBody(String body) {
        // 请求没有正文时返回空文本
        if (body == null || body.isEmpty()) {
            return "";
        }

        try {
            // ✅ 解析 JSON
            JsonNode jsonNode = objectMapper.readTree(body);

            // ✅ 重新序列化为紧凑格式（无空白、无 \r\n）
            return objectMapper.writeValueAsString(jsonNode);

        } catch (Exception e) {
            // 不是 JSON，直接移除换行符
            return body.replace("\r\n", "")
                    .replace("\r", "")
                    .replace("\n", "");
        }
    }

    /**
     * 将对象序列化成json字符串
     * 使用项目配置的序列化规则生成 JSON 文本。
     *
     * @param value javaBean
     * @param <T>   T 泛型标记
     * @return jsonString json字符串
     */
    public static <T> String toJson(T value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
        }
        return null;
    }

    /**
     * 将对象序列化成 json byte 数组
     * 将序列化结果作为字节数组返回。
     *
     * @param object javaBean
     * @return jsonString json字符串
     */
    public static byte[] toJsonAsBytes(Object object) {
        try {
            return objectMapper.writeValueAsBytes(object);
        } catch (JacksonException e) {
            log.error(e.getMessage(), e);
            throw Exceptions.unchecked(e);
        }
    }

    /**
     * 兼容已有普通类型解析。
     * 错误时返回空值，新调用请按场景明确选择 parseStrict 或 parseOrNull。
     */
    public static <T> T parse(String content, Class<T> valueType) {
        return parseOrNull(content, valueType);
    }

    /**
     * 兼容已有泛型解析。
     * 沿用解析失败抛出异常的约定，不将错误集合转换为空集合。
     */
    public static <T> T parse(String content, TypeReference<T> typeReference) {
        return parseStrict(content, typeReference);
    }

    /**
     * 严格解析普通类型。
     * 格式不合法时向调用方传递原始解析异常。
     */
    public static <T> T parseStrict(String content, Class<T> valueType) {
        return objectMapper.readValue(content, valueType);
    }

    /**
     * 严格解析泛型类型。
     * 集合或元素格式不合法时向调用方传递原始解析异常。
     */
    public static <T> T parseStrict(String content, TypeReference<T> typeReference) {
        return objectMapper.readValue(content, typeReference);
    }

    /**
     * 容许普通类型解析失败。
     * 缺失或无效的数据按空值处理，不把原始正文写入日志。
     */
    public static <T> T parseOrNull(String content, Class<T> valueType) {
        try {
            return parseStrict(content, valueType);
        } catch (JacksonException | IllegalArgumentException exception) {
            return null;
        }
    }

    /**
     * 容许泛型解析失败。
     * 缺失或无效的数据按空值处理，适用于可忽略的缓存内容。
     */
    public static <T> T parseOrNull(String content, TypeReference<T> typeReference) {
        try {
            return parseStrict(content, typeReference);
        } catch (JacksonException | IllegalArgumentException exception) {
            return null;
        }
    }

    /**
     * 将json byte 数组反序列化成对象
     * 根据给定类型调用项目统一的反序列化入口。
     *
     * @param bytes     json bytes
     * @param valueType class
     * @param <T>       T 泛型标记
     * @return Bean
     */
    public static <T> T parse(byte[] bytes, Class<T> valueType) {
        try {
            return objectMapper.readValue(bytes, valueType);
        } catch (JacksonException e) {
            log.error(e.getMessage(), e);
            throw Exceptions.unchecked(e);
        }
    }


    /**
     * 将json反序列化成对象
     * 根据给定类型调用项目统一的反序列化入口。
     *
     * @param bytes         bytes
     * @param typeReference 泛型类型
     * @param <T>           T 泛型标记
     * @return Bean
     */
    public static <T> T parse(byte[] bytes, TypeReference<T> typeReference) {
        try {
            return objectMapper.readValue(bytes, typeReference);
        } catch (JacksonException e) {
            log.error(e.getMessage(), e);
            throw Exceptions.unchecked(e);
        }
    }

    /**
     * 将json反序列化成对象
     * 根据给定类型调用项目统一的反序列化入口。
     *
     * @param in        InputStream
     * @param valueType class
     * @param <T>       T 泛型标记
     * @return Bean
     */
    public static <T> T parse(InputStream in, Class<T> valueType) {
        try {
            return objectMapper.readValue(in, valueType);
        } catch (JacksonException e) {
            log.error(e.getMessage(), e);
            throw Exceptions.unchecked(e);
        }
    }

    /**
     * 将json反序列化成对象
     * 根据给定类型调用项目统一的反序列化入口。
     *
     * @param in            InputStream
     * @param typeReference 泛型类型
     * @param <T>           T 泛型标记
     * @return Bean
     */
    public static <T> T parse(InputStream in, TypeReference<T> typeReference) {
        try {
            return objectMapper.readValue(in, typeReference);
        } catch (JacksonException e) {
            log.error(e.getMessage(), e);
            throw Exceptions.unchecked(e);
        }
    }

    /**
     * 转换为映射。
     * 将输入的属性名和值映射成键值对。
     */
    public static Map<String, Object> toMap(String content) {
        try {
            return objectMapper.readValue(content, Map.class);
        } catch (JacksonException e) {
            log.error(e.getMessage(), e);
        }
        return null;
    }

    /**
     * 将json字符串转成 JsonNode
     * 将 JSON 解析为可逐级读取的节点树。
     *
     * @param jsonString jsonString
     * @return jsonString json字符串
     */
    public static JsonNode readTree(String jsonString) {
        try {
            return objectMapper.readTree(jsonString);
        } catch (JacksonException e) {
            log.error(e.getMessage(), e);
            throw Exceptions.unchecked(e);
        }
    }

    /**
     * 将json字符串转成 JsonNode
     * 将 JSON 解析为可逐级读取的节点树。
     *
     * @param in InputStream
     * @return jsonString json字符串
     */
    public static JsonNode readTree(InputStream in) {
        try {
            return objectMapper.readTree(in);
        } catch (JacksonException e) {
            log.error(e.getMessage(), e);
            throw Exceptions.unchecked(e);
        }
    }

    /**
     * 将json字符串转成 JsonNode
     * 将 JSON 解析为可逐级读取的节点树。
     *
     * @param content content
     * @return jsonString json字符串
     */
    public static JsonNode readTree(byte[] content) {
        try {
            return objectMapper.readTree(content);
        } catch (JacksonException e) {
            log.error(e.getMessage(), e);
            throw Exceptions.unchecked(e);
        }
    }
}
