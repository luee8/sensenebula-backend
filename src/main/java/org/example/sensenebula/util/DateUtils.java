package org.example.sensenebula.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 日期时间解析工具。边缘接口统一使用 yyyy-MM-dd HH:mm:ss。
 */
public final class DateUtils {

    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private DateUtils() {
    }

    public static LocalDateTime parseDateTime(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String v = value.trim();
        try {
            return LocalDateTime.parse(v, DATE_TIME);
        } catch (DateTimeParseException ignored) {
            try {
                // 兼容边缘接口偶尔只返回日期的情况。
                return LocalDate.parse(v, DATE).atStartOfDay();
            } catch (DateTimeParseException e) {
                return null;
            }
        }
    }

    public static LocalDateTime parseDateTimeOrNow(String value) {
        LocalDateTime parsed = parseDateTime(value);
        return parsed == null ? LocalDateTime.now() : parsed;
    }

    public static LocalDate parseDate(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim(), DATE);
        } catch (DateTimeParseException e) {
            LocalDateTime dt = parseDateTime(value);
            return dt == null ? null : dt.toLocalDate();
        }
    }

    public static String format(LocalDateTime value) {
        return value == null ? null : value.format(DATE_TIME);
    }
}
