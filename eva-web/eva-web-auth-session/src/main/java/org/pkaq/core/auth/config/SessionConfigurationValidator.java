package org.pkaq.core.auth.config;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.properties.EvaConfig;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** 在 Session 宿主启动时校验已绑定的会话策略。 */
@Component
@RequiredArgsConstructor
public class SessionConfigurationValidator implements SmartInitializingSingleton {
    private final EvaConfig config;

    @Override
    public void afterSingletonsInstantiated() {
        var auth = config.getAuth();
        if (!auth.isSessionEnabled()) {
            if (auth.isAuthenticationEnabled() && !auth.isOpenApiEnabled()) {
                throw new IllegalStateException("开启认证时必须启用设备会话或 OpenAPI 认证机制");
            }
            return;
        }
        var session = auth.getSession();
        Duration interval = session.getRotationInterval();
        Duration idle = session.getIdleTimeout();
        Duration absolute = session.getAbsoluteTimeout();
        if (interval == null || idle == null || absolute == null || interval.toMillis() <= 0
                || interval.compareTo(idle) >= 0 || idle.compareTo(absolute) > 0) {
            throw new IllegalStateException("会话期限必须满足 0 < 轮换间隔 < 空闲期限 <= 绝对期限");
        }
        // Spring Session 将最大空闲时间按 int 秒持久化。
        if (idle.getNano() != 0 || idle.getSeconds() > Integer.MAX_VALUE) {
            throw new IllegalStateException("会话空闲期限必须是 1 到 2147483647 之间的整秒数");
        }
        if (session.getTrustedOrigins() == null || session.getTrustedOrigins().stream()
                .anyMatch(origin -> origin == null || origin.isBlank() || origin.contains("*") || "null".equals(origin))) {
            throw new IllegalStateException("会话跨域来源必须逐项明确指定");
        }
    }
}
