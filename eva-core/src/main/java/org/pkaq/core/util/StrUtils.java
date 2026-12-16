package org.pkaq.core.util;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

import java.util.Objects;

/**
 * 字符串工具类
 *
 * @author from apache.common3
 */
public class StrUtils {
    /**
     * 判断是否为空白。
     * 将空值、空串及仅含空白字符的文本视为空白。
     */
    public static boolean isBlank(final CharSequence cs) {
        return StringUtils.isBlank(cs);
    }

    /**
     * 判断文本是否包含有效字符。
     * 排除空引用、空字符串及纯空白文本。
     */
    public static boolean isNotBlank(final CharSequence cs) {
        return StringUtils.isNotBlank(cs);
    }

    /**
     * 判断是否全部为空白文本。
     * 检查每个入参，任一值包含有效内容时不再判为空白。
     */
    public static boolean isAllBlank(final CharSequence... css) {
        return StringUtils.isAllBlank(css);
    }

    /**
     * 判断是否为空。
     * 将空引用和不含元素的输入视为空。
     */
    public static boolean isEmpty(final CharSequence cs) {
        return StringUtils.isEmpty(cs);
    }

    /**
     * 判断文本是否非空。
     * 检查字符串是否含有字符，不忽略空格。
     */
    public static boolean isNotEmpty(final CharSequence cs) {
        return StringUtils.isNotBlank(cs);
    }

    /**
     * 按分隔符拼接元素。
     * 按输入元素的次序组织结果字符串。
     */
    public static <T> String join(final T... elements) {
        return StringUtils.join(elements);
    }

    /**
     * 移除匹配的文本后缀。
     * 仅在末尾匹配指定内容时去除该后缀。
     */
    public static String removeEnd(final String str, final CharSequence remove) {
        return Strings.CS.removeEnd(str, remove);
    }

    /**
     * 转换为字符串或空值。
     * 有值时转为文本，空引用仍保留为空值。
     */
    public static String toStringOrNull(Object obj) {
        return Objects.toString(obj, null);
    }

    /**
     * 为空白文本提供默认值。
     * 当输入没有有效文本时返回调用方提供的替代内容。
     */
    public static <T extends CharSequence> T defaultIfBlank(final T str, final T defaultStr) {
        return StringUtils.defaultIfBlank(str, defaultStr);
    }

    /**
     * 开头含忽略大小写。
     * 在不区分大小写的条件下匹配文本开头。
     */
    public static boolean startsWithIgnoreCase(final CharSequence str, final CharSequence prefix) {
        return Strings.CI.startsWith(str, prefix);
    }
}
