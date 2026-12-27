package org.pkaq.eva.cache.config;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.core.util.json.JavaTimeModule;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import tools.jackson.databind.json.JsonMapper;

/**
 * 组装 Redis 数据访问模板与应用缓存策略。
 * @author PKAQ
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(EvaCacheProperties.class)
@RequiredArgsConstructor
public class RedisConfiguration {

    // 缓存只共享日期时间规则，保留会话计数器和 Redis 脚本需要的数值类型。
    private static final JacksonJsonRedisSerializer<Object> VALUE_SERIALIZER = new JacksonJsonRedisSerializer<>(
            JsonMapper.builder().addModule(new JavaTimeModule()).build(), Object.class);

    // 各缓存空间的过期策略
    private final EvaCacheProperties cacheProperties;

    /**
     * Redis模板。
     * 配置同步读写使用的连接工厂和键值序列化方式。
     *
     * @return 返回类型
     * 防止redis入库序列化乱码的问题
     *
     */
    @Bean
    @ConditionalOnMissingBean(RedisTemplate.class)
    public RedisTemplate<Object, Object> redisTemplate(RedisConnectionFactory redisConnectionFactory) {
        log.debug("初始化 Redis 緩存 --- --- --- -->");
        RedisTemplate<Object, Object> redisTemplate = new RedisTemplate<>();
        redisTemplate.setConnectionFactory(redisConnectionFactory);
        //key序列化
        redisTemplate.setKeySerializer(new StringRedisSerializer());
        //value序列化
        redisTemplate.setValueSerializer(VALUE_SERIALIZER);

        redisTemplate.afterPropertiesSet();
        return redisTemplate;
    }

    /**
     * 创建响应式 Redis 操作模板。
     * 将响应式连接与键值序列化上下文绑定。
     */
    @Bean
    @ConditionalOnMissingBean(ReactiveRedisTemplate.class)
    public ReactiveRedisTemplate<String, Object> reactiveRedisTemplate(
            ReactiveRedisConnectionFactory factory) {

        // String序列化器 (用于Key)
        StringRedisSerializer stringSerializer = new StringRedisSerializer();

        // 配置序列化上下文
        RedisSerializationContext<String, Object> serializationContext =
                RedisSerializationContext.<String, Object>newSerializationContext()
                        .key(stringSerializer)
                        .value(VALUE_SERIALIZER)
                        .hashKey(stringSerializer)
                        .hashValue(VALUE_SERIALIZER)
                        .build();

        return new ReactiveRedisTemplate<>(factory, serializationContext);
    }

    /**
     * 注册缓存管理器。
     * 统一管理按缓存名称访问的 Redis 条目。
     */
    @Bean
    @ConditionalOnMissingBean(CacheManager.class)
    public CacheManager cacheManager(RedisConnectionFactory redisConnectionFactory) {
        log.debug("初始化 redis 緩存 --- --- --- -->");
        RedisCacheConfiguration defaultCache = buildCache(Duration.ofMinutes(30));

        // 只为有独立策略的缓存覆盖默认配置
        if (null != cacheProperties.getConfig()) {
            Map<String, RedisCacheConfiguration> cacheMap = HashMap.newHashMap(cacheProperties.getConfig().size());

            cacheProperties.getConfig().forEach(item ->
                    cacheMap.put(item.getName(), buildCache(item.getTtl())));

            return RedisCacheManager.builder(RedisCacheWriter.nonLockingRedisCacheWriter(redisConnectionFactory))
                    .cacheDefaults(defaultCache)
                    .initialCacheNames(cacheMap.keySet())
                    .withInitialCacheConfigurations(cacheMap)
                    .build();
        } else {
            return RedisCacheManager.builder(RedisCacheWriter.nonLockingRedisCacheWriter(redisConnectionFactory))
                    .cacheDefaults(defaultCache)
                    .build();
        }

    }

    /**
     * 要启用spring缓存支持,需创建一个 CacheManager的 bean，CacheManager 接口有很多实现，这里Redis 的集成，用
     * RedisCacheManager这个实现类 Redis 不是应用的共享内存，它只是一个内存服务器，就像 MySql 似的，
     * 我们需要将应用连接到它并使用某种“语言”进行交互，因此我们还需要一个连接工厂以及一个 Spring 和 Redis 对话要用的
     * RedisTemplate， 这些都是 Redis 缓存所必需的配置，把它们都放在自定义的 CachingConfigurerSupport 中
     */
    private RedisCacheConfiguration buildCache(Duration ttl) {
        RedisCacheConfiguration redisCacheConfiguration = RedisCacheConfiguration.defaultCacheConfig();
        redisCacheConfiguration = redisCacheConfiguration.entryTtl(ttl)
                //如果是空值，不缓存
                .disableCachingNullValues()
                //设置key序列化器
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()))
                //设置value序列化器
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(VALUE_SERIALIZER));

        log.debug("自定义RedisCacheManager加载完成");

        return redisCacheConfiguration;
    }

}
