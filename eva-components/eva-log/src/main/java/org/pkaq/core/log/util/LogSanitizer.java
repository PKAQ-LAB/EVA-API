package org.pkaq.core.log.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

import java.util.regex.Pattern;

/**
 * 日志敏感数据脱敏与长度控制工具。
 *
 * @author PKAQ
 */
public final class LogSanitizer {
    private static final String MASK = "******";
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private static final int MAX_JSON_DEPTH = 32;
    private static final Pattern SECRET_FIELD_PATTERN = Pattern.compile(
            "(?i)(?:password|passwd|pwd|token|authorization|cookie|secret|api[-_]?key)"
    );
    private static final Pattern QUERY_SECRET_PATTERN = Pattern.compile(
            "(?i)([?&;](?:password|passwd|pwd|(?:session_|access_|refresh_)?token|authorization|cookie|secret|api[-_]?key)=)[^&#;\\s]*");
    private static final Pattern COOKIE_HEADER_PATTERN = Pattern.compile(
            "(?im)(\\b(?:set-)?cookie\\s*:\\s*)[^\\r\\n]*");
    private static final Pattern AUTHORIZATION_HEADER_PATTERN = Pattern.compile(
            "(?i)(\\bauthorization\\s*:\\s*)(?:bearer\\s+)?[^\\s,;]+");

    /**
     * 初始化日志脱敏器。
     * 限制外部实例化，调用方通过静态入口使用这些能力。
     */
    private LogSanitizer() {
    }

    /**
     * 判断日志参数路径是否指向凭据字段。
     * 按字段名匹配需遮蔽的凭据或敏感信息。
     *
     * @param fieldName 字段名或参数路径
     * @return 是否需要隐藏字段值
     */
    public static boolean isSecretField(String fieldName) {
        return fieldName != null && SECRET_FIELD_PATTERN.matcher(fieldName).find();
    }

    /**
     * 对 JSON 文本中的常见凭据字段脱敏并限制长度。
     * 遮蔽敏感字段并按日志长度上限截取内容。
     *
     * @param value 原始文本
     * @param maxLength 最大长度
     * @return 安全日志文本
     */
    public static String sanitize(String value, int maxLength) {
        // 保留空值，避免在日志里写入字面量 null
        if (value == null) {
            return null;
        }
        String sanitized = sanitizeContent(value, 0);

        // 脱敏后的内容没有超限时保留全文
        if (sanitized.length() <= maxLength) {
            return sanitized;
        }
        return sanitized.substring(0, maxLength) + "...[TRUNCATED]";
    }

    /**
     * 脱敏内容。
     * 将待写入日志的内容按脱敏规则处理。
     */
    private static String sanitizeContent(String value, int depth) {
        String trimmed = value.stripLeading();

        // 结构化文本按 JSON 字段递归脱敏
        if (trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.startsWith("\"")) {
            try {
                return sanitizeJson(JSON_MAPPER.readTree(value), depth).toString();
            } catch (JsonProcessingException ignored) {
                // 无法完整解析的结构化文本整体隐藏，不尝试用正则猜测凭据值的边界。
            }
        }

        // 无法可靠解析的结构化片段整体遮蔽，避免泄露原文
        if (value.indexOf('{') >= 0 || value.indexOf('"') >= 0 || value.indexOf('\\') >= 0
                || value.indexOf('[') >= 0 && isSecretField(value)) {
            return MASK;
        }
        String sanitized = QUERY_SECRET_PATTERN.matcher(value).replaceAll("$1" + MASK);
        sanitized = COOKIE_HEADER_PATTERN.matcher(sanitized).replaceAll("$1" + MASK);
        return AUTHORIZATION_HEADER_PATTERN.matcher(sanitized).replaceAll("$1" + MASK);
    }

    /**
     * 脱敏JSON。
     * 按字段检查 JSON 内容，遮蔽敏感值。
     */
    private static JsonNode sanitizeJson(JsonNode node, int depth) {
        // 超过嵌套上限时停止展开敏感负载
        if (depth >= MAX_JSON_DEPTH) {
            return TextNode.valueOf(MASK);
        }

        // 按对象属性名识别敏感字段并递归处理其余内容
        if (node instanceof ObjectNode object) {
            object.properties().forEach(entry -> object.set(entry.getKey(), isSecretField(entry.getKey())
                    ? TextNode.valueOf(MASK) : sanitizeJson(entry.getValue(), depth + 1)));
        }
        // 数组保留先后顺序并分别处理各元素
        else if (node instanceof ArrayNode array) {
            // 逐个替换数组中的脱敏结果
            for (int index = 0; index < array.size(); index++) {
                array.set(index, sanitizeJson(array.get(index), depth + 1));
            }
        }
        // 文本节点还需检查内部嵌套的敏感内容
        else if (node.isTextual()) {
            return TextNode.valueOf(sanitizeContent(node.textValue(), depth + 1));
        }
        return node;
    }
}
