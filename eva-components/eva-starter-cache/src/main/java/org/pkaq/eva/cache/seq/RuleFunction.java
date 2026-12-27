package org.pkaq.eva.cache.seq;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.pkaq.eva.cache.CacheCodes;
import org.pkaq.eva.core.exception.BizException;

/**
 * 自定义序列号规则生成工具
 *
 * @author PKAQ
 */
public class RuleFunction {
    // 数据所属租户 ID
    private final String tenantId;

    // 流水号序列存储
    private final SequenceRepository sequenceRepository;

    /**
     * 初始化流水号规则的计算环境。
     * 将当前租户与序号存储绑定，隔离不同租户的计数。
     */
    public RuleFunction(String tenantId, SequenceRepository sequenceRepository) {
        this.tenantId = tenantId;
        this.sequenceRepository = sequenceRepository;
    }

    /**
     * 生成编号中的日期部分。
     * 用调用方指定的格式输出当天日期。
     */
    public static String date(String pattern) {
        return LocalDate.now().format(DateTimeFormatter.ofPattern(pattern));
    }

    /**
     * 取得流水号前缀。
     * 未指定前缀时使用空串，避免编号中混入空值文本。
     */
    public static String prefix(String prefix) {
        return prefix != null ? prefix : "";
    }

    /**
     * 生成当前周期的流水序号。
     * Redis 继续从一递增，输出编号时按指定起始值偏移，不重置已有计数。
     */
    public String seq(int start, int length, String resetPeriod) {
        String datePattern = getDatePattern(resetPeriod);
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern(datePattern));
        long seqNum = sequenceRepository.getNextSequence(tenantId, date, resetPeriod);
        long number = Math.addExact(seqNum, start - 1L);

        return String.format(Locale.ROOT, "%0" + length + "d", number);
    }

    /**
     * 确定流水号的日期精度。
     * 将重置周期映射为相应的年、月或日格式。
     */
    private String getDatePattern(String resetPeriod) {
        // 按重置周期决定日期在序号中的精度
        return switch (resetPeriod) {
            case "D", "DAILY" -> "yyyyMMdd";
            case "M", "MONTHLY" -> "yyyyMM";
            case "Y", "YEARLY", "YY" -> "yyyy";
            default -> throw new BizException(CacheCodes.SERVER_ERROR_CACHE_PERIOD, resetPeriod);
        };
    }
}
