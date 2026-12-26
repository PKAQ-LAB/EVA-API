package org.pkaq.core.cache.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * 绑定 EVA 的缓存空间与过期策略，未列出的缓存沿用 Redis 管理器的默认策略。
 */
@Data
@ConfigurationProperties(prefix = "eva.cache")
public class EvaCacheProperties {
    // 各个缓存空间及其过期策略
    private List<CacheObject> config;

    /**
     * 定义单个缓存空间的名称和数据存活时长。
     */
    @Data
    public static class CacheObject {
        // 缓存名
        private String name = "default";

        // 缓存过期时间
        private Duration ttl = Duration.ZERO;
    }
}
