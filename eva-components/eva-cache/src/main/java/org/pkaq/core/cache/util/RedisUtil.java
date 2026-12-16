package org.pkaq.core.cache.util;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.util.json.JsonUtil;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * @author PKAQ
 * redis 操作工具类
 */
@Component
@RequiredArgsConstructor
public class RedisUtil {

    // Redis 数据访问模板
    private final RedisTemplate<Object, Object> redisTemplate;

    /**
     * 设置 String 类型 key-value
     * 通过 Redis 的 set 操作处理缓存键对应的值。
     *
     * @param key
     * @param value
     */
    public void set(String key, String value) {
        redisTemplate.opsForValue().set(key, value);
    }

    /**
     * 获取 String 类型 key-value
     * 通过 Redis 的 get 操作处理缓存键对应的值。
     *
     * @param key
     * @return
     */
    public String get(String key) {
        return (String) redisTemplate.opsForValue().get(key);
    }

    /**
     * 读取对象值。
     * 通过 Redis 的 get 操作处理缓存键对应的值。
     *
     * @param key
     * @return
     *
     */
    public Object getObjectValue(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    /**
     * 模糊查询
     * 通过 Redis 的 keys 操作处理目标缓存键。
     *
     * @param key
     * @return
     */
    public Set<Object> keys(String key) {
        return this.redisTemplate.keys(key);
    }

    /**
     * 模糊查询
     * 先按模式查找键，再读取匹配条目的值。
     *
     * @param key
     * @return
     */
    public Map<String, ?> getAll(String key) {
        Set<Object> keys = redisTemplate.keys(key + "*");
        Map<String, Object> map = new LinkedHashMap<>(keys.size());

        keys.stream().forEach(item -> {
            map.put(item + "", JsonUtil.parse(this.get(item + ""), Map.class));
        });

        return map;
    }

    /**
     * 模糊查询
     * 从返回键中移除缓存前缀，并解析存储的业务数据。
     *
     * @param key
     * @return
     */
    public Map<String, ?> getPureAll(String key) {
        Set<Object> keys = redisTemplate.keys(key + "*");
        Map<String, Object> map = new LinkedHashMap<>(keys.size());

        int subIndex = key.length() + 2;

        keys.stream().forEach(item -> {
            String k = item + "";
            k = k.substring(subIndex);
            Object value = this.getObjectValue(item + "");

            // 对字符串形式的缓存值执行反序列化
            if (null != value && value instanceof String) {
                map.put(k, JsonUtil.parse(String.valueOf(value), Map.class));
            } else {
                map.put(k, value);
            }
        });

        return map;
    }

    /**
     * 使用游标按缓存条目前缀读取数据，避免阻塞 Redis 的 KEYS 命令。
     * 遍历匹配键并去掉前缀，过滤扫描期间已失效的值。
     *
     * @param cacheName 缓存名称
     * @param entryPrefix 缓存条目前缀，空字符串表示全部条目
     * @return 去除缓存名称前缀后的键值集合
     */
    public Map<String, ?> scanPureAll(String cacheName, String entryPrefix) {
        String cachePrefix = cacheName + "::";
        String safeEntryPrefix = entryPrefix == null ? "" : entryPrefix;
        ScanOptions options = ScanOptions.scanOptions()
                .match(cachePrefix + safeEntryPrefix + "*")
                .count(500)
                .build();
        Map<String, Object> result = new LinkedHashMap<>();
        try (Cursor<Object> cursor = this.redisTemplate.scan(options)) {
            cursor.forEachRemaining(item -> {
                String storedKey = String.valueOf(item);

                // 忽略不属于本次扫描前缀的键
                if (!storedKey.startsWith(cachePrefix)) {
                    return;
                }
                Object value = this.getObjectValue(storedKey);

                // 文本值需要先恢复为业务对象
                if (value instanceof String text) {
                    result.put(storedKey.substring(cachePrefix.length()), JsonUtil.parse(text, Map.class));
                }
                // 保留仍存在的缓存条目，跳过扫描期间已过期的值
                else if (value != null) {
                    result.put(storedKey.substring(cachePrefix.length()), value);
                }
            });
        }
        return result;
    }

    /**
     * 设置 String 类型 key-value 并添加过期时间 (毫秒单位)
     * 通过 Redis 的 set 操作处理缓存键对应的值。
     *
     * @param key
     * @param value
     * @param time  过期时间,毫秒单位
     */
    public void setForTimeMS(String key, String value, long time) {
        redisTemplate.opsForValue().set(key, value, time, TimeUnit.MILLISECONDS);
    }

    /**
     * 设置 String 类型 key-value 并添加过期时间 (分钟单位)
     * 通过 Redis 的 set 操作处理缓存键对应的值。
     *
     * @param key
     * @param value
     * @param time  过期时间,分钟单位
     */
    public void setForTimeMIN(String key, String value, long time) {
        redisTemplate.opsForValue().set(key, value, time, TimeUnit.MINUTES);
    }


    /**
     * 设置 String 类型 key-value 并添加过期时间 (分钟单位)
     * 通过 Redis 的 set 操作处理缓存键对应的值。
     *
     * @param key
     * @param value
     * @param time  过期时间,分钟单位
     */
    public void setForTimeCustom(String key, String value, long time, TimeUnit type) {
        redisTemplate.opsForValue().set(key, value, time, type);
    }

    /**
     * 如果 key 存在则覆盖,并返回旧值.
     * 如果不存在,返回null 并添加
     *
     * @param key
     * @param value
     * @return
     */
    public String getAndSet(String key, String value) {
        return (String) redisTemplate.opsForValue().getAndSet(key, value);
    }


    /**
     * 批量添加 key-value (重复的键会覆盖)
     * 通过 Redis 的 multiSet 操作处理缓存键对应的值。
     *
     * @param keyAndValue
     */
    public void batchSet(Map<String, String> keyAndValue) {
        redisTemplate.opsForValue().multiSet(keyAndValue);
    }

    /**
     * 批量添加 key-value 只有在键不存在时,才添加
     * map 中只要有一个key存在,则全部不添加
     *
     * @param keyAndValue
     */
    public void batchSetIfAbsent(Map<String, String> keyAndValue) {
        redisTemplate.opsForValue().multiSetIfAbsent(keyAndValue);
    }

    /**
     * 对一个 key-value 的值进行加减操作,
     * 如果该 key 不存在 将创建一个key 并赋值该 number
     * 如果 key 存在,但 value 不是长整型 ,将报错
     *
     * @param key
     * @param number
     */
    public Long increment(String key, long number) {
        return redisTemplate.opsForValue().increment(key, number);
    }

    /**
     * 对一个 key-value 的值进行加减操作,
     * 如果该 key 不存在 将创建一个key 并赋值该 number
     * 如果 key 存在,但 value 不是 纯数字 ,将报错
     *
     * @param key
     * @param number
     */
    public Double increment(String key, double number) {
        return redisTemplate.opsForValue().increment(key, number);
    }


    /**
     * 给一个指定的 key 值附加过期时间
     * 按指定时长及时间单位刷新目标键的生存期限。
     *
     * @param key
     * @param time
     * @param type
     * @return
     */
    public boolean expire(String key, long time, TimeUnit type) {
        return redisTemplate.boundValueOps(key).expire(time, type);
    }

    /**
     * 移除指定key 的过期时间
     * 保留原有键值，仅移除自动过期时间。
     *
     * @param key
     * @return
     */
    public boolean persist(String key) {
        return redisTemplate.boundValueOps(key).persist();
    }


    /**
     * 获取指定key 的过期时间
     * 使用目标键读取 Redis 维护的剩余时长。
     *
     * @param key
     * @return
     */
    public Long getExpire(String key) {
        return redisTemplate.boundValueOps(key).getExpire();
    }

    /**
     * 修改 key
     * 通过原键定位条目并为其指定新名称。
     *
     * @param key
     */
    public void rename(String key, String newKey) {
        redisTemplate.boundValueOps(key).rename(newKey);
    }

    /**
     * 删除 key-value
     * 通过 Redis 的 delete 操作处理目标缓存键。
     *
     * @param key
     * @return
     */
    public boolean delete(String key) {
        return redisTemplate.delete(key);
    }

    //hash操作

    /**
     * 添加 Hash 键值对
     * 通过 Redis 的 put 操作处理哈希字段。
     *
     * @param key
     * @param hashKey
     * @param value
     */
    public void put(String key, String hashKey, String value) {
        redisTemplate.opsForHash().put(key, hashKey, value);
    }

    /**
     * 批量添加 hash 的 键值对
     * 有则覆盖,没有则添加
     *
     * @param key
     * @param map
     */
    public void putAll(String key, Map<String, String> map) {
        redisTemplate.opsForHash().putAll(key, map);
    }

    /**
     * 添加 hash 键值对. 不存在的时候才添加
     * 通过 Redis 的 putIfAbsent 操作处理哈希字段。
     *
     * @param key
     * @param hashKey
     * @param value
     * @return
     */
    public boolean putIfAbsent(String key, String hashKey, String value) {
        return redisTemplate.opsForHash().putIfAbsent(key, hashKey, value);
    }

    /**
     * 删除指定 hash 的 HashKey
     * 通过 Redis 的 delete 操作处理哈希字段。
     *
     * @param key
     * @param hashKeys
     * @return 删除成功的 数量
     */
    public Long delete(String key, Object[] hashKeys) {
        return redisTemplate.opsForHash().delete(key, hashKeys);
    }

    /**
     * 给指定 hash 的 hashkey 做增减操作
     * 通过 Redis 的 increment 操作处理哈希字段。
     *
     * @param key
     * @param hashKey
     * @param number
     * @return
     */
    public Long increment(String key, String hashKey, long number) {
        return redisTemplate.opsForHash().increment(key, hashKey, number);
    }

    /**
     * 给指定 hash 的 hashkey 做增减操作
     * 通过 Redis 的 increment 操作处理哈希字段。
     *
     * @param key
     * @param hashKey
     * @param number
     * @return
     */
    public Double increment(String key, String hashKey, Double number) {
        return redisTemplate.opsForHash().increment(key, hashKey, number);
    }

    /**
     * 获取指定 key 下的 hashkey
     * 通过 Redis 的 get 操作处理哈希字段。
     *
     * @param key
     * @param hashKey
     * @return
     */
    public Object getHashKey(String key, String hashKey) {
        return redisTemplate.opsForHash().get(key, hashKey);
    }


    /**
     * 获取 key 下的 所有  hashkey 和 value
     * 通过 Redis 的 entries 操作处理哈希字段。
     *
     * @param key
     * @return
     */
    public Map<Object, Object> getHashEntries(String key) {
        return redisTemplate.opsForHash().entries(key);
    }

    /**
     * 验证指定 key 下 有没有指定的 hashkey
     * 通过 Redis 的 hasKey 操作处理哈希字段。
     *
     * @param key
     * @param hashKey
     * @return
     */
    public boolean hashKey(String key, String hashKey) {
        return redisTemplate.opsForHash().hasKey(key, hashKey);
    }

    /**
     * 获取 key 下的 所有 hashkey 字段名
     * 通过 Redis 的 keys 操作处理哈希字段。
     *
     * @param key
     * @return
     */
    public Set<Object> hashKeys(String key) {
        return redisTemplate.opsForHash().keys(key);
    }


    /**
     * 获取指定 hash 下面的 键值对 数量
     * 通过 Redis 的 size 操作处理哈希字段。
     *
     * @param key
     * @return
     */
    public Long hashSize(String key) {
        return redisTemplate.opsForHash().size(key);
    }

    //List 操作

    /**
     * 指定 list 从左入栈
     * 通过 Redis 的 leftPush 操作处理列表元素。
     *
     * @param key
     * @return 当前队列的长度
     */
    public Long leftPush(String key, Object value) {
        return redisTemplate.opsForList().leftPush(key, value);
    }

    /**
     * 指定 list 从左出栈
     * 如果列表没有元素,会堵塞到列表一直有元素或者超时为止
     *
     * @param key
     * @return 出栈的值
     */
    public Object leftPop(String key) {
        return redisTemplate.opsForList().leftPop(key);
    }

    /**
     * 从左边依次入栈
     * 导入顺序按照 Collection 顺序
     * 如: a b c => c b a
     *
     * @param key
     * @param values
     * @return
     */
    public Long leftPushAll(String key, Collection<Object> values) {
        return redisTemplate.opsForList().leftPushAll(key, values);
    }

    /**
     * 指定 list 从右入栈
     * 通过 Redis 的 rightPush 操作处理列表元素。
     *
     * @param key
     * @return 当前队列的长度
     */
    public Long rightPush(String key, Object value) {
        return redisTemplate.opsForList().rightPush(key, value);
    }

    /**
     * 指定 list 从右出栈
     * 如果列表没有元素,会堵塞到列表一直有元素或者超时为止
     *
     * @param key
     * @return 出栈的值
     */
    public Object rightPop(String key) {
        return redisTemplate.opsForList().rightPop(key);
    }

    /**
     * 从右边依次入栈
     * 导入顺序按照 Collection 顺序
     * 如: a b c => a b c
     *
     * @param key
     * @param values
     * @return
     */
    public Long rightPushAll(String key, Collection<Object> values) {
        return redisTemplate.opsForList().rightPushAll(key, values);
    }


    /**
     * 根据下标获取值
     * 通过 Redis 的 index 操作处理列表元素。
     *
     * @param key
     * @param index
     * @return
     */
    public Object popIndex(String key, long index) {
        return redisTemplate.opsForList().index(key, index);
    }


    /**
     * 获取列表指定长度
     * 通过 Redis 的 size 操作处理列表元素。
     *
     * @param key
     * @param index
     * @return
     */
    public Long listSize(String key, long index) {
        return redisTemplate.opsForList().size(key);
    }


    /**
     * 获取列表 指定范围内的所有值
     * 通过 Redis 的 range 操作处理列表元素。
     *
     * @param key
     * @param start
     * @param end
     * @return
     */
    public List<Object> listRange(String key, long start, long end) {
        return redisTemplate.opsForList().range(key, start, end);
    }


    /**
     * 删除 key 中 值为 value 的 count 个数.
     * 通过 Redis 的 remove 操作处理列表元素。
     *
     * @param key
     * @param count
     * @param value
     * @return 成功删除的个数
     */
    public Long listRemove(String key, long count, Object value) {
        return redisTemplate.opsForList().remove(key, count, value);
    }


    /**
     * 删除 列表 [start,end] 以外的所有元素
     * 通过 Redis 的 trim 操作处理列表元素。
     *
     * @param key
     * @param start
     * @param end
     */
    public void listTrim(String key, long start, long end) {
        redisTemplate.opsForList().trim(key, start, end);

    }

    /**
     * 将 key 右出栈,并左入栈到 key2
     * 通过 Redis 的 rightPopAndLeftPush 操作处理列表元素。
     *
     * @param key  右出栈的列表
     * @param key2 左入栈的列表
     * @return 操作的值
     */
    public Object rightPopAndLeftPush(String key, String key2) {
        return redisTemplate.opsForList().rightPopAndLeftPush(key, key2);

    }

    //set 操作  无序不重复集合

    /**
     * 添加 set 元素
     * 通过 Redis 的 add 操作处理集合成员。
     *
     * @param key
     * @param values
     * @return
     */
    public Long add(String key, Object[] values) {
        return redisTemplate.opsForSet().add(key, values);
    }

    /**
     * 获取两个集合的差集
     * 通过 Redis 的 difference 操作处理集合成员。
     *
     * @param key
     * @param otherkey
     * @return
     */
    public Set<Object> difference(String key, String otherkey) {
        return redisTemplate.opsForSet().difference(key, otherkey);
    }

    /**
     * 获取 key 和 集合  collections 中的 key 集合的差集
     * 通过 Redis 的 difference 操作处理集合成员。
     *
     * @param key
     * @return
     */
    public Set<Object> difference(String key, Collection<Object> otherKeys) {
        return redisTemplate.opsForSet().difference(key, otherKeys);
    }

    /**
     * 将  key 与 otherkey 的差集 ,添加到新的 newKey 集合中
     * 通过 Redis 的 differenceAndStore 操作处理集合成员。
     *
     * @param key
     * @param otherkey
     * @param newKey
     * @return 返回差集的数量
     */
    public Long differenceAndStore(String key, String otherkey, String newKey) {
        return redisTemplate.opsForSet().differenceAndStore(key, otherkey, newKey);
    }

    /**
     * 将 key 和 集合  collections 中的 key 集合的差集 添加到  newkey 集合中
     * 通过 Redis 的 differenceAndStore 操作处理集合成员。
     *
     * @param key
     * @param otherKeys
     * @param newKey
     * @return 返回差集的数量
     */
    public Long differenceAndStore(String key, Collection<Object> otherKeys, String newKey) {
        return redisTemplate.opsForSet().differenceAndStore(newKey, otherKeys, newKey);
    }

    /**
     * 删除一个或多个集合中的指定值
     * 通过 Redis 的 remove 操作处理集合成员。
     *
     * @param key
     * @param values
     * @return 成功删除数量
     */
    public Long remove(String key, Object... values) {
        return redisTemplate.opsForSet().remove(key, values);
    }

    /**
     * 根据key通配符批量删除 如 key:*
     * 通过 Redis 的 keys 操作处理目标缓存键。
     *
     * @param prex
     */
    public void remove(String prex) {
        Set<Object> keys = redisTemplate.keys(prex);

        // 有匹配键时才发出批量删除请求
        if (null != keys && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    /**
     * 随机移除一个元素,并返回出来
     * 通过 Redis 的 pop 操作处理集合成员。
     *
     * @param key
     * @return
     */
    public Object randomSetPop(String key) {
        return redisTemplate.opsForSet().pop(key);
    }

    /**
     * 随机获取一个元素
     * 通过 Redis 的 randomMember 操作处理集合成员。
     *
     * @param key
     * @return
     */
    public Object randomSet(String key) {
        return redisTemplate.opsForSet().randomMember(key);
    }

    /**
     * 随机获取指定数量的元素,同一个元素可能会选中两次
     * 通过 Redis 的 randomMembers 操作处理集合成员。
     *
     * @param key
     * @param count
     * @return
     */
    public List<Object> randomSet(String key, long count) {
        return redisTemplate.opsForSet().randomMembers(key, count);
    }

    /**
     * 随机获取指定数量的元素,去重(同一个元素只能选择两一次)
     * 通过 Redis 的 distinctRandomMembers 操作处理集合成员。
     *
     * @param key
     * @param count
     * @return
     */
    public Set<Object> randomSetDistinct(String key, long count) {
        return redisTemplate.opsForSet().distinctRandomMembers(key, count);
    }

    /**
     * 将 key 中的 value 转入到 destKey 中
     * 通过 Redis 的 move 操作处理集合成员。
     *
     * @param key
     * @param value
     * @param destKey
     * @return 返回成功与否
     */
    public boolean moveSet(String key, Object value, String destKey) {
        return redisTemplate.opsForSet().move(key, value, destKey);
    }

    /**
     * 无序集合的大小
     * 通过 Redis 的 size 操作处理集合成员。
     *
     * @param key
     * @return
     */
    public Long setSize(String key) {
        return redisTemplate.opsForSet().size(key);
    }

    /**
     * 判断 set 集合中 是否有 value
     * 通过 Redis 的 isMember 操作处理集合成员。
     *
     * @param key
     * @param value
     * @return
     */
    public boolean isMember(String key, Object value) {
        return redisTemplate.opsForSet().isMember(key, value);
    }

    /**
     * 返回 key 和 othere 的并集
     * 通过 Redis 的 union 操作处理集合成员。
     *
     * @param key
     * @param otherKey
     * @return
     */
    public Set<Object> unionSet(String key, String otherKey) {
        return redisTemplate.opsForSet().union(key, otherKey);
    }

    /**
     * 返回 key 和 otherKeys 的并集
     * 通过 Redis 的 union 操作处理集合成员。
     *
     * @param key
     * @param otherKeys key 的集合
     * @return
     */
    public Set<Object> unionSet(String key, Collection<Object> otherKeys) {
        return redisTemplate.opsForSet().union(key, otherKeys);
    }

    /**
     * 将 key 与 otherKey 的并集,保存到 destKey 中
     * 通过 Redis 的 unionAndStore 操作处理集合成员。
     *
     * @param key
     * @param otherKey
     * @param destKey
     * @return destKey 数量
     */
    public Long unionAndStoreSet(String key, String otherKey, String destKey) {
        return redisTemplate.opsForSet().unionAndStore(key, otherKey, destKey);
    }

    /**
     * 将 key 与 otherKey 的并集,保存到 destKey 中
     * 通过 Redis 的 unionAndStore 操作处理集合成员。
     *
     * @param key
     * @param otherKeys
     * @param destKey
     * @return destKey 数量
     */
    public Long unionAndStoreSet(String key, Collection<Object> otherKeys, String destKey) {
        return redisTemplate.opsForSet().unionAndStore(key, otherKeys, destKey);
    }

    /**
     * 返回集合中所有元素
     * 通过 Redis 的 members 操作处理集合成员。
     *
     * @param key
     * @return
     */
    public Set<Object> members(String key) {
        return redisTemplate.opsForSet().members(key);
    }

    //Zset 根据 socre 排序   不重复 每个元素附加一个 socre  double类型的属性(double 可以重复)

    /**
     * 添加 ZSet 元素
     * 通过 Redis 的 add 操作处理有序集合成员及分值。
     *
     * @param key
     * @param value
     * @param score
     */
    public boolean add(String key, Object value, double score) {
        return redisTemplate.opsForZSet().add(key, value, score);
    }

    /**
     * 批量添加 Zset <br>
     * Set<TypedTuple<Object>> tuples = new HashSet<>();<br>
     * TypedTuple<Object> objectTypedTuple1 = new DefaultTypedTuple<Object>("zset-5",9.6);<br>
     * tuples.add(objectTypedTuple1);
     *
     * @param key
     * @param tuples
     * @return
     */
    public Long batchAddZset(String key, Set<TypedTuple<Object>> tuples) {
        return redisTemplate.opsForZSet().add(key, tuples);
    }

    /**
     * Zset 删除一个或多个元素
     * 通过 Redis 的 remove 操作处理有序集合成员及分值。
     *
     * @param key
     * @param values
     * @return
     */
    public Long removeZset(String key, Object[] values) {
        return redisTemplate.opsForZSet().remove(key, values);
    }

    /**
     * 对指定的 zset 的 value 值 , socre 属性做增减操作
     * 通过 Redis 的 incrementScore 操作处理有序集合成员及分值。
     *
     * @param key
     * @param value
     * @param score
     * @return
     */
    public Double incrementScore(String key, Object value, double score) {
        return redisTemplate.opsForZSet().incrementScore(key, value, score);
    }

    /**
     * 获取 key 中指定 value 的排名(从0开始,从小到大排序)
     * 通过 Redis 的 rank 操作处理有序集合成员及分值。
     *
     * @param key
     * @param value
     * @return
     */
    public Long rank(String key, Object value) {
        return redisTemplate.opsForZSet().rank(key, value);
    }

    /**
     * 获取 key 中指定 value 的排名(从0开始,从大到小排序)
     * 通过 Redis 的 reverseRank 操作处理有序集合成员及分值。
     *
     * @param key
     * @param value
     * @return
     */
    public Long reverseRank(String key, Object value) {
        return redisTemplate.opsForZSet().reverseRank(key, value);
    }

    /**
     * 获取索引区间内的排序结果集合(从0开始,从小到大,带上分数)
     * 通过 Redis 的 rangeWithScores 操作处理有序集合成员及分值。
     *
     * @param key
     * @param start
     * @param end
     * @return
     */
    public Set<TypedTuple<Object>> rangeWithScores(String key, long start, long end) {
        return redisTemplate.opsForZSet().rangeWithScores(key, start, end);
    }

    /**
     * 获取索引区间内的排序结果集合(从0开始,从小到大,只有列名)
     * 通过 Redis 的 range 操作处理有序集合成员及分值。
     *
     * @param key
     * @param start
     * @param end
     * @return
     */
    public Set<Object> range(String key, long start, long end) {
        return redisTemplate.opsForZSet().range(key, start, end);
    }

    /**
     * 获取分数范围内的 [min,max] 的排序结果集合 (从小到大,只有列名)
     * 通过 Redis 的 rangeByScore 操作处理有序集合成员及分值。
     *
     * @param key
     * @param min
     * @param max
     * @return
     */
    public Set<Object> rangeByScore(String key, double min, double max) {
        return redisTemplate.opsForZSet().rangeByScore(key, min, max);
    }

    /**
     * 获取分数范围内的 [min,max] 的排序结果集合 (从小到大,集合带分数)
     * 通过 Redis 的 rangeByScoreWithScores 操作处理有序集合成员及分值。
     *
     * @param key
     * @param min
     * @param max
     * @return
     */
    public Set<TypedTuple<Object>> rangeByScoreWithScores(String key, double min, double max) {
        return redisTemplate.opsForZSet().rangeByScoreWithScores(key, min, max);
    }

    /**
     * 返回 分数范围内 指定 count 数量的元素集合, 并且从 offset 下标开始(从小到大,不带分数的集合)
     * 通过 Redis 的 rangeByScore 操作处理有序集合成员及分值。
     *
     * @param key
     * @param min
     * @param max
     * @param offset 从指定下标开始
     * @param count  输出指定元素数量
     * @return
     */
    public Set<Object> rangeByScore(String key, double min, double max, long offset, long count) {
        return redisTemplate.opsForZSet().rangeByScore(key, min, max, offset, count);
    }

    /**
     * 返回 分数范围内 指定 count 数量的元素集合, 并且从 offset 下标开始(从小到大,带分数的集合)
     * 通过 Redis 的 rangeByScoreWithScores 操作处理有序集合成员及分值。
     *
     * @param key
     * @param min
     * @param max
     * @param offset 从指定下标开始
     * @param count  输出指定元素数量
     * @return
     */
    public Set<TypedTuple<Object>> rangeByScoreWithScores(String key, double min, double max, long offset, long count) {
        return redisTemplate.opsForZSet().rangeByScoreWithScores(key, min, max, offset, count);
    }

    /**
     * 获取索引区间内的排序结果集合(从0开始,从大到小,只有列名)
     * 通过 Redis 的 reverseRange 操作处理有序集合成员及分值。
     *
     * @param key
     * @param start
     * @param end
     * @return
     */
    public Set<Object> reverseRange(String key, long start, long end) {
        return redisTemplate.opsForZSet().reverseRange(key, start, end);
    }

    /**
     * 获取索引区间内的排序结果集合(从0开始,从大到小,带上分数)
     * 通过 Redis 的 reverseRangeWithScores 操作处理有序集合成员及分值。
     *
     * @param key
     * @param start
     * @param end
     * @return
     */
    public Set<TypedTuple<Object>> reverseRangeWithScores(String key, long start, long end) {
        return redisTemplate.opsForZSet().reverseRangeWithScores(key, start, end);
    }

    /**
     * 获取分数范围内的 [min,max] 的排序结果集合 (从大到小,集合不带分数)
     * 通过 Redis 的 reverseRangeByScore 操作处理有序集合成员及分值。
     *
     * @param key
     * @param min
     * @param max
     * @return
     */
    public Set<Object> reverseRangeByScore(String key, double min, double max) {
        return redisTemplate.opsForZSet().reverseRangeByScore(key, min, max);
    }

    /**
     * 获取分数范围内的 [min,max] 的排序结果集合 (从大到小,集合带分数)
     * 通过 Redis 的 reverseRangeByScoreWithScores 操作处理有序集合成员及分值。
     *
     * @param key
     * @param min
     * @param max
     * @return
     */
    public Set<TypedTuple<Object>> reverseRangeByScoreWithScores(String key, double min, double max) {
        return redisTemplate.opsForZSet().reverseRangeByScoreWithScores(key, min, max);
    }

    /**
     * 返回 分数范围内 指定 count 数量的元素集合, 并且从 offset 下标开始(从大到小,不带分数的集合)
     * 通过 Redis 的 reverseRangeByScore 操作处理有序集合成员及分值。
     *
     * @param key
     * @param min
     * @param max
     * @param offset 从指定下标开始
     * @param count  输出指定元素数量
     * @return
     */
    public Set<Object> reverseRangeByScore(String key, double min, double max, long offset, long count) {
        return redisTemplate.opsForZSet().reverseRangeByScore(key, min, max, offset, count);
    }

    /**
     * 返回 分数范围内 指定 count 数量的元素集合, 并且从 offset 下标开始(从大到小,带分数的集合)
     * 通过 Redis 的 reverseRangeByScoreWithScores 操作处理有序集合成员及分值。
     *
     * @param key
     * @param min
     * @param max
     * @param offset 从指定下标开始
     * @param count  输出指定元素数量
     * @return
     */
    public Set<TypedTuple<Object>> reverseRangeByScoreWithScores(String key, double min, double max, long offset, long count) {
        return redisTemplate.opsForZSet().reverseRangeByScoreWithScores(key, min, max, offset, count);
    }

    /**
     * 返回指定分数区间 [min,max] 的元素个数
     * 通过 Redis 的 count 操作处理有序集合成员及分值。
     *
     * @param key
     * @param min
     * @param max
     * @return
     */
    public long countZSet(String key, double min, double max) {
        return redisTemplate.opsForZSet().count(key, min, max);
    }

    /**
     * 返回 zset 集合数量
     * 通过 Redis 的 size 操作处理有序集合成员及分值。
     *
     * @param key
     * @return
     */
    public long sizeZset(String key) {
        return redisTemplate.opsForZSet().size(key);
    }

    /**
     * 获取指定成员的 score 值
     * 通过 Redis 的 score 操作处理有序集合成员及分值。
     *
     * @param key
     * @param value
     * @return
     */
    public Double score(String key, Object value) {
        return redisTemplate.opsForZSet().score(key, value);
    }

    /**
     * 删除指定索引位置的成员,其中成员分数按( 从小到大 )
     * 通过 Redis 的 removeRange 操作处理有序集合成员及分值。
     *
     * @param key
     * @param start
     * @param end
     * @return
     */
    public Long removeRange(String key, long start, long end) {
        return redisTemplate.opsForZSet().removeRange(key, start, end);
    }

    /**
     * 删除指定 分数范围 内的成员 [main,max],其中成员分数按( 从小到大 )
     * 通过 Redis 的 removeRangeByScore 操作处理有序集合成员及分值。
     *
     * @param key
     * @param min
     * @param max
     * @return
     */
    public Long removeRangeByScore(String key, double min, double max) {
        return redisTemplate.opsForZSet().removeRangeByScore(key, min, max);
    }

    /**
     * key 和 other 两个集合的并集,保存在 destKey 集合中, 列名相同的 score 相加
     * 通过 Redis 的 unionAndStore 操作处理有序集合成员及分值。
     *
     * @param key
     * @param otherKey
     * @param destKey
     * @return
     */
    public Long unionAndStoreZset(String key, String otherKey, String destKey) {
        return redisTemplate.opsForZSet().unionAndStore(key, otherKey, destKey);
    }

    /**
     * key 和 otherKeys 多个集合的并集,保存在 destKey 集合中, 列名相同的 score 相加
     * 通过 Redis 的 unionAndStore 操作处理有序集合成员及分值。
     *
     * @param key
     * @param otherKeys
     * @param destKey
     * @return
     */
    public Long unionAndStoreZset(String key, Collection<String> otherKeys, String destKey) {
        return redisTemplate.opsForZSet().unionAndStore(key, otherKeys, destKey);
    }

    /**
     * key 和 otherKey 两个集合的交集,保存在 destKey 集合中
     * 通过 Redis 的 intersectAndStore 操作处理有序集合成员及分值。
     *
     * @param key
     * @param otherKey
     * @param destKey
     * @return
     */
    public Long intersectAndStore(String key, String otherKey, String destKey) {
        return redisTemplate.opsForZSet().intersectAndStore(key, otherKey, destKey);
    }

    /**
     * key 和 otherKeys 多个集合的交集,保存在 destKey 集合中
     * 通过 Redis 的 intersectAndStore 操作处理有序集合成员及分值。
     *
     * @param key
     * @param otherKeys
     * @param destKey
     * @return
     */
    public Long intersectAndStore(String key, Collection<String> otherKeys, String destKey) {
        return redisTemplate.opsForZSet().intersectAndStore(key, otherKeys, destKey);
    }

}
