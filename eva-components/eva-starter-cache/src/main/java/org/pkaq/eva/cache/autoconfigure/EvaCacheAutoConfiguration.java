package org.pkaq.eva.cache.autoconfigure;

import org.pkaq.eva.cache.config.CacheConfiguration;
import org.pkaq.eva.cache.config.RedisConfiguration;
import org.pkaq.eva.cache.seq.SequenceGenerator;
import org.pkaq.eva.cache.seq.SequenceRepository;
import org.pkaq.eva.cache.store.RedisIdempotencyStore;
import org.pkaq.eva.cache.util.RedisUtil;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Import;

/**
 * 注册缓存与流水号。
 * 由 eva-starter-cache 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@EnableCaching
@Import({
        CacheConfiguration.class, RedisConfiguration.class, RedisIdempotencyStore.class, RedisUtil.class,
        SequenceGenerator.class, SequenceRepository.class
})
public class EvaCacheAutoConfiguration {
}
