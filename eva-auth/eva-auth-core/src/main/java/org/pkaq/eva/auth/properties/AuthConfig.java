package org.pkaq.eva.auth.properties;

import lombok.Setter;
import org.pkaq.eva.access.properties.EvaConfig;

/**
 * 绑定认证协议的会话、开放接口、注册和 Cookie 配置。
 */
public class AuthConfig extends EvaConfig {
    // 认证 Cookie 的发送策略
    @Setter
    private Cookie cookie = new Cookie();

    /**
     * 创建启用认证组件的配置对象。
     * 共享访问策略与认证实现读取同一组配置值。
     */
    public AuthConfig() {
        super(new Auth());
    }

    /**
     * 获取完整认证策略。
     * 返回构造时提供的认证配置，供协议实现读取并绑定。
     */
    @Override
    public Auth getAuth() {
        return (Auth) super.getAuth();
    }

    /**
     * 读取Cookie。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public Cookie getCookie() {
        return null == this.cookie ? new Cookie() : cookie;
    }
}
