package org.pkaq.autoconfigure;

import org.pkaq.core.cache.config.CacheConfiguration;
import org.pkaq.core.cache.config.RedisConfiguration;
import org.pkaq.core.cache.seq.SequenceGenerator;
import org.pkaq.core.cache.seq.SequenceRepository;
import org.pkaq.core.cache.store.RedisIdempotencyStore;
import org.pkaq.core.cache.util.RedisUtil;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Import;

/**
 * 注册缓存与流水号。
 * 由 eva-cache 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@EnableCaching
@Import({
        CacheConfiguration.class, RedisConfiguration.class, RedisIdempotencyStore.class, RedisUtil.class,
        SequenceGenerator.class, SequenceRepository.class
})
public class EvaCacheAutoConfiguration {
}
