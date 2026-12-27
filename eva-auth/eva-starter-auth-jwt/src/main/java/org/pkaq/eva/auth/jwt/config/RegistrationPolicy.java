package org.pkaq.eva.auth.jwt.config;

import org.pkaq.eva.auth.properties.AuthConfig;

/**
 * 自助注册的统一公开入口条件，配置失效时安全关闭。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public final class RegistrationPolicy {
    /**
     * 限制注册策略实例化。
     * 注册开关和路由判断共用静态策略。
     */
    private RegistrationPolicy() {
    }

    /**
     * 判断注册是否仅在独立模式和有效JWT认证下开启。
     * 仅在单体部署且注册开关开启时允许。
     */
    public static boolean isEnabled(AuthConfig config, JwtAccessProperties access) {
        return config.getAuth().getRegistration().isEnabled() && "standalone".equalsIgnoreCase(config.getMode())
                && !config.getTenant().isEnable() && access.active(config.getAuth());
    }

    /**
     * 判断请求是否为已开启的精确POST注册入口。
     * 限制为策略开启后的指定 POST 注册地址。
     */
    public static boolean isPublicRequest(AuthConfig config, JwtAccessProperties access, String method, String path) {
        return isEnabled(config, access) && "POST".equals(method) && "/auth/register".equals(path);
    }
}
