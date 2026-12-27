package org.pkaq.eva.auth.session.model;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Spring Session 身份凭据；公开审计编号另存为会话属性。
 */
public final class SessionKey {
    private static final Pattern FORMAT = Pattern.compile("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}");

    // 用于验证当前设备身份的会话密钥
    private final String value;

    /**
     * 封装会话标识。
     * 保存已生成或通过格式校验的凭据。
     */
    private SessionKey(String value) {
        this.value = value;
    }

    /**
     * 生成随机会话标识。
     * 使用新的 UUID 为当前登录创建独立凭据。
     */
    public static SessionKey create() {
        return new SessionKey(UUID.randomUUID().toString());
    }

    /**
     * 校验客户端会话标识。
     * 只接受长度与格式均符合要求的值。
     */
    public static SessionKey parse(String value) {
        return value != null && value.length() == 36 && FORMAT.matcher(value).matches() ? new SessionKey(value) : null;
    }

    /**
     * 仅在交付凭据及访问会话仓库时使用。
     * 返回客户端交付和存储查找所使用的原值。
     */
    public String wireValue() {
        return value;
    }
}
