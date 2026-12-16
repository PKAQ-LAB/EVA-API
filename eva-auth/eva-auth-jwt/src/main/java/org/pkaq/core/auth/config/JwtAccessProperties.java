package org.pkaq.core.auth.config;

import lombok.Getter;
import lombok.Setter;
import org.pkaq.core.properties.Auth;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.AntPathMatcher;

import java.util.Arrays;

/** Web JWT 入口的开关和请求范围，仅随 JWT 实现注册。 */
@Getter
@Setter
@ConfigurationProperties("eva.auth.jwt")
public class JwtAccessProperties {
    private boolean enabled = true;
    private String[] paths;

    public boolean active(Auth auth) {
        return enabled && auth.isAuthenticationEnabled();
    }

    public boolean matches(Auth auth, String path) {
        if (!active(auth) || path == null) {
            return false;
        }
        if (paths == null || paths.length == 0) {
            return true;
        }
        AntPathMatcher matcher = new AntPathMatcher();
        return Arrays.stream(paths).anyMatch(pattern -> matcher.match(pattern, path));
    }
}
