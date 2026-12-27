package org.pkaq.eva.sys.dict.cache;

import java.util.LinkedHashMap;
import java.util.Map;
import org.pkaq.eva.cache.util.RedisUtil;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.pkaq.eva.sys.constant.DictConstants;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

/**
 * 字典内部缓存；来源必须由服务端核验后显式传入。
 * @author PKAQ
 * @date 2026-11-01
 */
@Component
public class DictCacheHelper {
    // Redis 缓存操作工具
    private final RedisUtil redisUtil;

    // 缓存策略配置
    private final Cache cache;

    /**
     * 初始化字典缓存。
     * 取得字典缓存区域及范围清理所需的 Redis 访问对象。
     */
    public DictCacheHelper(CacheManager cacheManager, RedisUtil redisUtil) {
        this.cache = cacheManager.getCache(DictConstants.CACHE_DICTDATA);
        this.redisUtil = redisUtil;
    }

    /**
     * 不从临时线程上下文或客户端参数猜测归属。
     */
    public record Owner(
            // 数据所属的数据库模式
            String schema,
            // 字典所属的系统或业务分类
            String category) {
        /**
         * 核验字典缓存归属。
         * 限制数据库模式名称并检查字典分类。
         */
        public Owner {
            // 限定字典缓存的库名和分类，防止来源混用
            if (schema == null || !schema.matches("[a-z_][a-z0-9_]{0,62}")
                    || !("SYSTEM".equals(category) || "BUSINESS".equals(category))) {
                throw new IllegalArgumentException("字典缓存来源非法");
            }
        }

        /**
         * 生成来源隔离前缀。
         * 组合缓存版本、数据库模式和字典分类。
         */
        String prefix() {
            return "v2::" + schema + "::" + category + "::";
        }
    }

    /**
     * 仅读取已确认来源的第二版键，旧版键不参与命中。
     * 按来源和编码定位缓存并还原明细映射。
     */
    @SuppressWarnings("unchecked")
    public Map<String, String> get(Owner owner, String code) {
        Cache.ValueWrapper value = cache.get(key(owner, code));
        return value == null ? null : JsonUtil.parse((String) value.get(), LinkedHashMap.class);
    }

    /**
     * 只接收受控数据库读取形成的完整字典值。
     * 将有序明细序列化后写入独立来源的缓存键。
     */
    public void cachePut(Owner owner, String code, Map<String, String> items) {
        cache.put(key(owner, code), JsonUtil.toJson(items));
    }

    /**
     * 提交回调使用已捕获来源，无须重新绑定上下文。
     * 只清除当前来源与编码对应的缓存。
     */
    public void remove(Owner owner, String code) {
        cache.evict(key(owner, code));
    }

    /**
     * 限定非空精确前缀，禁止全缓存清理及读取旧键。
     * 按模式和分类前缀扫描，避免影响其他来源。
     */
    public void removeAll(Owner owner) {
        String prefix = owner.prefix();
        Map<?, ?> entries = redisUtil.scanPureAll(DictConstants.CACHE_DICTDATA, prefix);

        // 仅清理已取得的字典缓存条目
        if (entries != null) {
            entries.keySet().stream().map(String::valueOf)
                    .filter(value -> value.startsWith(prefix)).forEach(cache::evict);
        }
    }

    /**
     * 构造字典缓存标识。
     * 核实编码非空并拼接模式、分类和字典编码。
     */
    private String key(Owner owner, String code) {
        // 禁止用空字典编码构造缓存键
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("字典编码不能为空");
        }
        return owner.prefix() + code;
    }
}
