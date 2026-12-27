package org.pkaq.eva.auth.jwt.config;

import java.util.Arrays;
import lombok.Getter;
import lombok.Setter;
import org.pkaq.eva.auth.properties.Auth;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.AntPathMatcher;

/**
 * Web JWT 入口的开关和请求范围，仅随 JWT 实现注册。
 */
@Getter
@Setter
@ConfigurationProperties("eva.auth.jwt")
public class JwtAccessProperties {
    // 是否启用 JWT 认证
    private boolean enabled = true;

    // 需要 JWT 认证的请求路径
    private String[] paths;

    /**
     * 判断是否启用令牌认证。
     * 同时核对模块开关和应用认证总开关。
     */
    public boolean active(Auth auth) {
        return enabled && auth.isAuthenticationEnabled();
    }

    /**
     * 确定令牌认证覆盖范围。
     * 认证启用后按配置路径判断是否处理当前请求。
     */
    public boolean matches(Auth auth, String path) {
        // 认证未启用或路径未知时不匹配受保护接口
        if (!active(auth) || path == null) {
            return false;
        }

        // 未限制路径时对全部请求启用认证
        if (paths == null || paths.length == 0) {
            return true;
        }
        AntPathMatcher matcher = new AntPathMatcher();
        return Arrays.stream(paths).anyMatch(pattern -> matcher.match(pattern, path));
    }
}
