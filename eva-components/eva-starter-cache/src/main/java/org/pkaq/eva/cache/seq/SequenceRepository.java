package org.pkaq.eva.cache.seq;

import java.time.Year;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;
import org.pkaq.eva.cache.CacheCodes;
import org.pkaq.eva.core.exception.BizException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.types.Expiration;
import org.springframework.stereotype.Repository;

/**
 * 在 Redis 中维护不同租户的计数键及重置周期。
 * @author PKAQ
 */
@Repository
public class SequenceRepository {
    // 月序号沿用六位年月键。
    private static final DateTimeFormatter MONTH_KEY = DateTimeFormatter.ofPattern("yyyyMM");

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
        long days = expirationDays(date, resetPeriod);
        long seqNum = redisTemplate.opsForValue().increment(redisKey);

        // 仅在生成首个序号时设置过期时间，避免后续调用延后重置
        if (seqNum == 1) {
            redisTemplate.expire(redisKey, Expiration.milliseconds(TimeUnit.DAYS.toMillis(days)));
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
     * 计算计数键的保留天数。
     * 计数随日期键切换，旧键保留一个完整周期，按键中的年月计算闰年和闰月。
     */
    private long expirationDays(String date, String resetPeriod) {
        // 在递增前识别周期，非法规则不能占用序号。
        return switch (resetPeriod) {
            case "D", "DAILY" -> 1;
            case "M", "MONTHLY" -> YearMonth.parse(date, MONTH_KEY).lengthOfMonth();
            case "Y", "YEARLY", "YY" -> Year.parse(date).length();
            default -> throw new BizException(CacheCodes.SERVER_ERROR_CACHE_PERIOD, resetPeriod);
        };
    }
}
