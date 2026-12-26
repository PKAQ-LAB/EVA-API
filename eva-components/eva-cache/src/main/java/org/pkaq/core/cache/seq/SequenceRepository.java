package org.pkaq.core.cache.seq;

import org.pkaq.core.cache.CacheCodes;
import org.pkaq.core.exception.BizException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.types.Expiration;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

/**
 * 在 Redis 中维护不同租户的计数键及重置周期。
 * @author PKAQ
 */
@Repository
public class SequenceRepository {

    // Redis 数据访问模板
    private final StringRedisTemplate redisTemplate;

    /**
     * 初始化序列仓储。
     * 通过构造参数设置redisTemplate，供实例后续使用。
     */
    public SequenceRepository(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 读取下一个序列。
     * 使用相同业务键上的计数器分配下一个序号。
     */
    public long getNextSequence(String tenantId, String date, String resetPeriod) {
        String redisKey = buildRedisKey(tenantId, date);
        long seqNum = redisTemplate.opsForValue().increment(redisKey);

        // 仅在生成首个序号时设置过期时间，避免后续调用延后重置
        if (seqNum == 1) {
            resetSequenceExpiration(redisKey, resetPeriod);
        }
        return seqNum;
    }

    /**
     * 构造流水号计数键。
     * 以租户和序号规则区分 Redis 中的计数空间。
     */
    private String buildRedisKey(String tenantId, String date) {
        return String.format("seq:%s:%s", tenantId, date);
    }

    /**
     * 重设序列的到期时间。
     * 按序号重置周期设置计数键的生存时间。
     */
    private void resetSequenceExpiration(String redisKey, String resetPeriod) {
        long duration;

        // 将重置周期换算为计数键的过期边界
        TimeUnit timeUnit = switch (resetPeriod) {
            case "D" -> {
                duration = 1;
                yield TimeUnit.DAYS;
            }
            case "M" -> {
                duration = LocalDate.now().lengthOfMonth();
                yield TimeUnit.DAYS;
            }
            case "Y" -> {
                duration = 365;
                yield TimeUnit.DAYS;
            }
            default ->
                    throw new BizException(CacheCodes.SERVER_ERROR_CACHE_PERIOD, "Unsupported reset period: " + resetPeriod);
        };
        redisTemplate.expire(redisKey, Expiration.milliseconds(timeUnit.toMillis(duration)));
    }
}
