package org.pkaq.core.cache.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;

/**
 * 验证缓存配置独立绑定并应用到 Redis 管理器的实际缓存空间。
 */
class EvaCachePropertiesTest {
    // 以连接工厂替身完成模板和缓存管理器装配，不连接外部 Redis
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(RedisConfiguration.class)
            .withBean(RedisConnectionFactory.class, () -> mock(RedisConnectionFactory.class))
            .withBean(ReactiveRedisConnectionFactory.class, () -> mock(ReactiveRedisConnectionFactory.class));

    /**
     * 验证未声明缓存清单时的过期策略。
     * 通过管理器动态创建的缓存仍使用三十分钟有效期。
     */
    @Test
    void appliesDefaultPolicyWithoutConfiguration() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(EvaCacheProperties.class).hasSingleBean(CacheManager.class);
            assertThat(context.getBean(EvaCacheProperties.class).getConfig()).isNull();
            assertPolicy(context.getBean(CacheManager.class), "unlisted", Duration.ofMinutes(30));
        });
    }

    /**
     * 验证配置列表与逐项默认值。
     * 使用原配置键设置具名缓存、永久缓存和省略名称的缓存，并核对未列出空间的回退策略。
     */
    @Test
    void appliesNamedCachePolicies() {
        runner.withPropertyValues("eva.cache.config[0].name=uploadfiles", "eva.cache.config[0].ttl=1d",
                "eva.cache.config[1].name=dictdata", "eva.cache.config[2].ttl=15m").run(context -> {
            assertThat(context).hasSingleBean(EvaCacheProperties.class).hasSingleBean(CacheManager.class);
            CacheManager manager = context.getBean(CacheManager.class);
            assertThat(manager.getCacheNames()).contains("uploadfiles", "dictdata", "default");
            assertPolicy(manager, "uploadfiles", Duration.ofDays(1));
            assertPolicy(manager, "dictdata", Duration.ZERO);
            assertPolicy(manager, "default", Duration.ofMinutes(15));
            assertPolicy(manager, "unlisted", Duration.ofMinutes(30));
        });
    }

    /**
     * 核对实际缓存的过期时间和空值策略。
     * 从已装配的缓存读取有效配置，避免只验证属性对象。
     */
    private void assertPolicy(CacheManager manager, String name, Duration expected) {
        RedisCache cache = assertInstanceOf(RedisCache.class, manager.getCache(name));
        var policy = cache.getCacheConfiguration();
        assertThat(policy.getTtlFunction().getTimeToLive("key", "value")).isEqualTo(expected);
        assertThat(policy.getAllowCacheNullValues()).isFalse();
    }
}
