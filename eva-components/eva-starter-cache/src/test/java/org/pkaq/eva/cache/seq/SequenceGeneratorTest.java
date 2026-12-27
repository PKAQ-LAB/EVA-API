package org.pkaq.eva.cache.seq;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.pkaq.eva.core.exception.BizException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.types.Expiration;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证流水号表达式、历史计数键和周期过期策略。
 */
class SequenceGeneratorTest {
    /**
     * 验证文档中的组合表达式。
     * 在同一表达式中调用前缀、日期和序号函数，并从指定值递增。
     */
    @Test
    void evaluatesDocumentedRule() {
        var store = mock(SequenceRepository.class);
        when(store.getNextSequence(anyString(), anyString(), anyString())).thenReturn(1L, 2L);
        var generator = new SequenceGenerator(store);
        String rule = "#prefix('ORD') + '-' + #date('yyMM') + '-' + #seq(100,5,'MONTHLY')";
        String prefix = "ORD-" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyMM")) + "-";

        assertEquals(prefix + "00100", generator.generateSeqNum("9", rule));
        assertEquals(prefix + "00101", generator.generateSeqNum("9", rule));
    }

    /**
     * 检查旧语法和周期别名。
     * 相同租户按日、月、年沿用原 Redis 键，已有计数不重置，位数不足时保留完整序号。
     */
    @ParameterizedTest
    @CsvSource({"D, DAILY, yyyyMMdd", "M, MONTHLY, yyyyMM", "Y, YEARLY, yyyy", "Y, YY, yyyy"})
    void reusesPeriodKeys(String period, String alias, String pattern) {
        var redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> counters = mock();
        when(redis.opsForValue()).thenReturn(counters);
        String key = "seq:9:" + LocalDate.now().format(DateTimeFormatter.ofPattern(pattern));
        when(counters.increment(key)).thenReturn(99L, 100L);
        var generator = new SequenceGenerator(new SequenceRepository(redis));

        assertEquals("99", generator.generateSeqNum("9", "#s.seq(1,2,'" + period + "')"));
        assertEquals("100", generator.generateSeqNum("9", "#seq(1,2,'" + alias + "')"));
    }

    /**
     * 验证年度和月度计数的存活天数。
     * 依据计数键中的年份和月份区分平年、闰年和二月。
     */
    @ParameterizedTest
    @CsvSource({"2024, Y, 366", "2025, YEARLY, 365", "202402, M, 29", "202502, MONTHLY, 28"})
    void keepsFullPeriod(String date, String period, int days) {
        var redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> counters = mock();
        when(redis.opsForValue()).thenReturn(counters);
        String key = "seq:9:" + date;
        when(counters.increment(key)).thenReturn(1L);

        assertEquals(1L, new SequenceRepository(redis).getNextSequence("9", date, period));
        verify(redis).expire(key, Expiration.milliseconds(TimeUnit.DAYS.toMillis(days)));
    }

    /**
     * 验证无效周期的拒绝路径。
     * 在写入 Redis 前报告业务异常，避免无效规则消耗序号。
     */
    @Test
    void rejectsInvalidPeriod() {
        var redis = mock(StringRedisTemplate.class);
        var store = new SequenceRepository(redis);

        assertThrows(BizException.class, () -> store.getNextSequence("9", "2024", "INVALID"));
        verifyNoInteractions(redis);
    }
}
