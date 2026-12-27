package org.pkaq.eva.core.util.date;

import java.time.format.DateTimeFormatter;

/**
 * 集中定义日期、时间及日期时间的标准格式和格式化器。
 */
public interface DatePatterns {
    // 标准日期格式
    String NORM_DATE_PATTERN = "yyyy-MM-dd";

    // 标准日期时间格式
    String NORM_DATETIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    // 标准时间格式
    String NORM_TIME_PATTERN = "HH:mm:ss";

    // 标准日期格式化器
    DateTimeFormatter NORM_DATE_FORMATTER = DateTimeFormatter.ofPattern(NORM_DATE_PATTERN);

    // 标准日期时间格式化器
    DateTimeFormatter NORM_DATETIME_FORMATTER = DateTimeFormatter.ofPattern(NORM_DATETIME_PATTERN);

    // 标准时间格式化器
    DateTimeFormatter NORM_TIME_FORMATTER = DateTimeFormatter.ofPattern(NORM_TIME_PATTERN);
}
