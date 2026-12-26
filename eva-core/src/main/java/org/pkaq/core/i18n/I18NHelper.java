package org.pkaq.core.i18n;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.codes.BizCode;
import org.pkaq.core.codes.CommonCodes;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 国际化工具类
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class I18NHelper {
    // 国际化消息源
    private final MessageSource messageSource;

    /**
     * 获取本地化消息。
     * 使用消息键定位当前语言的业务文案。
     */
    public String getMsg(BizCode bizCode) {
        return getMsg(bizCode, (Object[]) null);
    }

    /**
     * 按统一优先级解析业务文案。
     * 共享成功码按操作区分，其他业务码优先查编码，再查枚举键，最后使用默认模板。
     */
    public String getMsg(BizCode bizCode, Object... args) {
        String code = bizCode.getCode();
        String[] keys = CommonCodes.OPERATE_SUCCESS.getCode().equals(code)
                ? new String[]{bizCode.getKey()} : new String[]{code, bizCode.getKey()};
        var message = new DefaultMessageSourceResolvable(keys, args, bizCode.getMsg());
        return messageSource.getMessage(message, LocaleContextHolder.getLocale());
    }

    /**
     * 获取本地化消息。
     * 依据消息键及语言环境解析展示文案。
     *
     * @param msg ：对应messages配置的key.
     *
     */
    public String getMessage(String msg) {
        // 只去除国际化资源键的外层标记
        if (msg.startsWith("{") && msg.endsWith("}")) {
            // 花括号包裹的
            msg = msg.substring(1, msg.length() - 1);
        }

        return this.getMessage(msg, new Object[]{}, msg);
    }

    /**
     * 获取code值
     * 依据消息键及语言环境解析展示文案。
     */
    public String getMessage(String code, String defaultMessage) {
        return this.getMessage(code, null, defaultMessage);
    }

    /**
     * 获取code值
     * 依据消息键及语言环境解析展示文案。
     */
    public String getMessage(String code, String defaultMessage, Locale locale) {
        return this.getMessage(code, null, defaultMessage, locale);
    }

    /**
     * 获取code值
     * 依据消息键及语言环境解析展示文案。
     */
    public String getMessage(String code, Locale locale) {
        return this.getMessage(code, null, "", locale);
    }

    /**
     * 获取本地化消息。
     * 依据消息键及语言环境解析展示文案。
     *
     * @param code ：对应messages配置的key.
     * @param args : 数组参数.
     *
     */
    public String getMessage(String code, Object[] args) {
        return this.getMessage(code, args, "");
    }

    /**
     * 获取code值
     * 依据消息键及语言环境解析展示文案。
     */
    public String getMessage(String key, Object[] args, Locale locale) {
        return this.getMessage(key, args, "", locale);
    }

    /**
     * 获取本地化消息。
     * 依据消息键及语言环境解析展示文案。
     *
     * @param key            ：对应messages配置的key.
     * @param args           : 数组参数.
     * @param defaultMessage : 没有设置key的时候的默认值.
     *
     */
    public String getMessage(String key, Object[] args, String defaultMessage) {
        Locale locale = LocaleContextHolder.getLocale();
        return this.getMessage(key, args, defaultMessage, locale);
    }

    /**
     * 指定语言.
     * 依据消息键及语言环境解析展示文案。
     */
    public String getMessage(String key, Object[] args, String defaultMessage, Locale locale) {
        return messageSource.getMessage(key, args, defaultMessage, locale);
    }
}
