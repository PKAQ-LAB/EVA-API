package org.pkaq.eva.auth.session.config;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

/**
 * 在 Session 宿主启动时校验已绑定的会话策略。
 */
@Component
@RequiredArgsConstructor
public class SessionConfigurationValidator implements SmartInitializingSingleton {
    // EVA 应用配置
    private final AuthConfig config;

    /**
     * 核验会话认证配置。
     * 在组件就绪后检查认证模块和会话依赖是否匹配。
     */
    @Override
    public void afterSingletonsInstantiated() {
        var auth = config.getAuth();

        // 关闭会话认证后检查是否还存在可用的认证入口
        if (!auth.isSessionEnabled()) {
            // 启用认证却未配置可用认证方式时阻止启动
            if (auth.isAuthenticationEnabled() && !auth.isOpenApiEnabled()) {
                throw new IllegalStateException("开启认证时必须启用设备会话或 OpenAPI 认证机制");
            }
            return;
        }
        var session = auth.getSession();
        Duration interval = session.getRotationInterval();
        Duration idle = session.getIdleTimeout();
        Duration absolute = session.getAbsoluteTimeout();

        // 校验活动轮换、空闲和绝对期限的先后关系
        if (interval == null || idle == null || absolute == null || interval.toMillis() <= 0
                || interval.compareTo(idle) >= 0 || idle.compareTo(absolute) > 0) {
            throw new IllegalStateException("会话期限必须满足 0 < 轮换间隔 < 空闲期限 <= 绝对期限");
        }
        // Spring Session 将最大空闲时间按 int 秒持久化。
        if (idle.getNano() != 0 || idle.getSeconds() > Integer.MAX_VALUE) {
            throw new IllegalStateException("会话空闲期限必须是 1 到 2147483647 之间的整秒数");
        }

        // 校验允许网页写入的可信来源配置
        if (session.getTrustedOrigins() == null || session.getTrustedOrigins().stream()
                .anyMatch(origin -> origin == null || origin.isBlank() || origin.contains("*") || "null".equals(origin))) {
            throw new IllegalStateException("会话跨域来源必须逐项明确指定");
        }
    }
}
