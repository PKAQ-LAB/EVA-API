package org.pkaq.eva.core.util.date;

import java.text.ParseException;
import java.time.LocalDateTime;
import java.util.Date;
import org.apache.commons.lang3.time.DateFormatUtils;

/**
 * 提供日期时间解析、格式化、时间偏移以及自然日边界计算。
 */
public class DateUtils {
    /**
     * 按指定格式输出日期。
     * 将时间值交给日期格式化工具生成目标文本。
     */
    public static String format(Date date, String format) {
        return DateFormatUtils.format(date, format);
    }

    /**
     * 添加日期。
     * 在给定日期基础上按天数偏移。
     */
    public static Date addDay(Date date, int offset) {
        return org.apache.commons.lang3.time.DateUtils.addDays(date, offset);
    }

    /**
     * 按小时调整时间。
     * 在给定时间基础上按小时偏移。
     */
    public static Date addHours(Date date, int offset) {
        return org.apache.commons.lang3.time.DateUtils.addHours(date, offset);
    }

    /**
     * 获取当前时间。
     * 按当前系统时钟生成时间值。
     */
    public static String now() {
        return LocalDateTime.now().format(DatePatterns.NORM_DATETIME_FORMATTER);
    }

    /**
     * 解析日期。
     * 用约定的日期格式解释输入文本。
     */
    public static Date parseDate(String date) throws ParseException {
        return org.apache.commons.lang3.time.DateUtils.parseDate(date, DatePatterns.NORM_DATE_PATTERN);
    }

    /**
     * 解析日期时间。
     * 将包含时分秒的日期文本还原为时间值。
     */
    public static Date parseDateTime(String date) throws ParseException {
        return org.apache.commons.lang3.time.DateUtils.parseDate(date, DatePatterns.NORM_DATETIME_PATTERN);
    }

    /**
     * 解析日期。
     * 用约定的日期格式解释输入文本。
     */
    public static Date parseDate(String date, String pattern) throws ParseException {
        return org.apache.commons.lang3.time.DateUtils.parseDate(date, pattern);
    }

    /**
     * 开始转换日期。
     * 将时间对齐到当天零点。
     */
    public static Date beginOfDay(Date date) {
        return org.apache.commons.lang3.time.DateUtils.truncate(date, java.util.Calendar.DAY_OF_MONTH);
    }
}
