package org.pkaq.eva.core.codes;

import java.util.Locale;

/**
 * 枚举基类
 *
 * @author PKAQ
 */
public interface BizCode {
    /**
     * 获取本地化消息。
     * 使用消息键定位当前语言的业务文案。
     */
    String getMsg();

    /**
     * 读取编码。
     * 返回持久化或响应协议使用的稳定编码。
     */
    String getCode();

    /**
     * 读取前缀。
     * 提供错误码所在业务域的前缀。
     */
    String getPrefix();

    /**
     * 生成业务消息的国际化索引。
     * 组合业务域和错误标识，供语言资源查找。
     */
    default String getKey() {
        String prefix = getPrefix() + ".";

        // 枚举错误码使用枚举信息构造消息键
        if (this instanceof Enum<?> item) {
            return prefix + item.name().toLowerCase(Locale.ROOT);
        }
        return prefix + getCode();
    }
}
