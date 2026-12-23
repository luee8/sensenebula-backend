package org.example.sensenebula.service;

import org.example.sensenebula.util.DateUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统计分析服务。
 *
 * <p>统计口径：
 * - 抓拍按 capture_time 聚合，告警按 alarm_time 聚合；
 * - 人脸命中率 = 白名单/黑名单命中数 ÷ 抓拍总数；
 * - 告警办结率 = (HANDLED + IGNORED) ÷ 告警总数；
 * - 趋势/分布/排行优先查询数据库视图，办结率使用 fn_alarm_close_rate。</p>
 */
@Service
public class StatsService {

    private final JdbcTemplate jdbcTemplate;

    public StatsService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 首页/概览指标。start/end 为空时按当天统计。
     */
    public Map<String, Object> overview(String start, String end, Long channelId) {
        LocalDate startDate = StringUtils.hasText(start) ? DateUtils.parseDate(start) : LocalDate.now();
        LocalDate endDate = StringUtils.hasText(end) ? DateUtils.parseDate(end) : LocalDate.now();
        if (startDate == null) {
            startDate = LocalDate.now();
        }
        if (endDate == null) {
            endDate = LocalDate.now();
        }
        java.time.LocalDateTime startTime = startDate.atStartOfDay();
        java.time.LocalDateTime endTime = endDate.plusDays(1).atStartOfDay();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("startDate", startDate.toString());
        result.put("endDate", endDate.toString());

        String channelWhere = channelId == null ? "" : " AND channel_id = ?";
        List<Object> captureArgs = new ArrayList<>();
        captureArgs.add(startTime);
        captureArgs.add(endTime);
        if (channelId != null) {
            captureArgs.add(channelId);
        }
        Long captureCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM capture_record WHERE capture_time >= ? AND capture_time < ?" + channelWhere,
                Long.class, captureArgs.toArray());
        result.put("captureCount", captureCount == null ? 0 : captureCount);

        List<Object> alarmArgs = new ArrayList<>();
        alarmArgs.add(startTime);
        alarmArgs.add(endTime);
        if (channelId != null) {
            alarmArgs.add(channelId);
        }
        String alarmWhere = " WHERE a.alarm_time >= ? AND a.alarm_time < ?"
                + (channelId == null ? "" : " AND c.channel_id = ?");
        Map<String, Object> statusCounts = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS total, "
                        + "SUM(CASE WHEN a.alarm_status='PENDING' THEN 1 ELSE 0 END) AS pending, "
                        + "SUM(CASE WHEN a.alarm_status='PROCESSING' THEN 1 ELSE 0 END) AS processing, "
                        + "SUM(CASE WHEN a.alarm_status='HANDLED' THEN 1 ELSE 0 END) AS handled, "
                        + "SUM(CASE WHEN a.alarm_status='IGNORED' THEN 1 ELSE 0 END) AS ignored "
                        + "FROM alarm a JOIN capture_record c ON c.capture_id = a.capture_id"
                        + alarmWhere, alarmArgs.toArray());
        result.put("alarmCount", number(statusCounts.get("total")));
        result.put("pendingCount", number(statusCounts.get("pending")));
        result.put("processingCount", number(statusCounts.get("processing")));
        result.put("handledCount", number(statusCounts.get("handled")));
        result.put("ignoredCount", number(statusCounts.get("ignored")));

        // 人脸命中率：白名单/黑名单命中数 / 抓拍总数。
        List<Object> hitArgs = new ArrayList<>();
        hitArgs.add(startTime);
        hitArgs.add(endTime);
        if (channelId != null) {
            hitArgs.add(channelId);
        }
        Map<String, Object> hit = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS total, "
                        + "COALESCE(SUM(CASE WHEN d.match_result IN ('WHITE','BLACK') THEN 1 ELSE 0 END), 0) AS hits "
                        + "FROM capture_record c JOIN face_capture_detail d ON d.capture_id = c.capture_id "
                        + "WHERE c.capture_time >= ? AND c.capture_time < ?"
                        + (channelId == null ? "" : " AND c.channel_id = ?"), hitArgs.toArray());
        long hitTotal = number(hit.get("total"));
        long hits = number(hit.get("hits"));
        result.put("faceHitRate", hitTotal == 0 ? 0 : round(hits * 100.0 / hitTotal));

        // 告警办结率：优先使用数据库函数；带通道过滤时用等价 SQL。
        double closeRate;
        if (channelId == null) {
            Double rate = jdbcTemplate.queryForObject(
                    "SELECT fn_alarm_close_rate(?, ?)", Double.class, startDate, endDate);
            closeRate = rate == null ? 0 : rate;
        } else {
            long close = number(statusCounts.get("handled")) + number(statusCounts.get("ignored"));
            long total = number(statusCounts.get("total"));
            closeRate = total == 0 ? 0 : round(close * 100.0 / total);
        }
        result.put("alarmCloseRate", round(closeRate));
        return result;
    }

    /** 按日抓拍/告警趋势。 */
    public List<Map<String, Object>> trend(String start, String end, Long channelId) {
        LocalDate startDate = StringUtils.hasText(start) ? DateUtils.parseDate(start) : LocalDate.now().minusDays(6);
        LocalDate endDate = StringUtils.hasText(end) ? DateUtils.parseDate(end) : LocalDate.now();
        if (startDate == null) {
            startDate = LocalDate.now().minusDays(6);
        }
        if (endDate == null) {
            endDate = LocalDate.now();
        }
        Map<String, Map<String, Object>> merged = new LinkedHashMap<>();
        List<Object> captureArgs = new ArrayList<>();
        captureArgs.add(startDate);
        captureArgs.add(endDate);
        String captureChannel = "";
        if (channelId != null) {
            captureChannel = " AND channel_id = ?";
            captureArgs.add(channelId);
        }
        List<Map<String, Object>> captures = jdbcTemplate.queryForList(
                "SELECT stat_date, SUM(capture_count) AS capture_count FROM v_daily_capture_stat "
                        + "WHERE stat_date >= ? AND stat_date <= ?" + captureChannel
                        + " GROUP BY stat_date ORDER BY stat_date", captureArgs.toArray());
        for (Map<String, Object> row : captures) {
            String date = String.valueOf(row.get("stat_date"));
            Map<String, Object> item = merged.computeIfAbsent(date, k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("date", k);
                m.put("captureCount", 0);
                m.put("alarmCount", 0);
                return m;
            });
            item.put("captureCount", number(row.get("capture_count")));
        }
        List<Map<String, Object>> alarms;
        if (channelId == null) {
            alarms = jdbcTemplate.queryForList(
                    "SELECT stat_date, SUM(alarm_count) AS alarm_count FROM v_daily_alarm_stat "
                            + "WHERE stat_date >= ? AND stat_date <= ? GROUP BY stat_date ORDER BY stat_date",
                    startDate, endDate);
        } else {
            alarms = jdbcTemplate.queryForList(
                    "SELECT DATE(a.alarm_time) AS stat_date, COUNT(*) AS alarm_count "
                            + "FROM alarm a JOIN capture_record c ON c.capture_id = a.capture_id "
                            + "WHERE a.alarm_time >= ? AND a.alarm_time < ? AND c.channel_id = ? "
                            + "GROUP BY DATE(a.alarm_time) ORDER BY stat_date",
                    startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay(), channelId);
        }
        for (Map<String, Object> row : alarms) {
            String date = String.valueOf(row.get("stat_date"));
            Map<String, Object> item = merged.computeIfAbsent(date, k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("date", k);
                m.put("captureCount", 0);
                m.put("alarmCount", 0);
                return m;
            });
            item.put("alarmCount", number(row.get("alarm_count")));
        }
        return new ArrayList<>(merged.values());
    }

    /** 告警类型分布、状态分布。 */
    public Map<String, Object> distribution(String start, String end, Long channelId) {
        LocalDate startDate = StringUtils.hasText(start) ? DateUtils.parseDate(start) : LocalDate.now().minusDays(29);
        LocalDate endDate = StringUtils.hasText(end) ? DateUtils.parseDate(end) : LocalDate.now();
        if (startDate == null) {
            startDate = LocalDate.now().minusDays(29);
        }
        if (endDate == null) {
            endDate = LocalDate.now();
        }
        String channelJoin = channelId == null ? "" : " AND c.channel_id = ?";
        List<Object> args = new ArrayList<>();
        args.add(startDate.atStartOfDay());
        args.add(endDate.plusDays(1).atStartOfDay());
        if (channelId != null) {
            args.add(channelId);
        }
        List<Map<String, Object>> byType = jdbcTemplate.queryForList(
                "SELECT a.alarm_type, COUNT(*) AS count FROM alarm a "
                        + "JOIN capture_record c ON c.capture_id = a.capture_id "
                        + "WHERE a.alarm_time >= ? AND a.alarm_time < ?" + channelJoin
                        + " GROUP BY a.alarm_type ORDER BY count DESC", args.toArray());
        List<Map<String, Object>> byStatus = jdbcTemplate.queryForList(
                "SELECT a.alarm_status AS status, COUNT(*) AS count FROM alarm a "
                        + "JOIN capture_record c ON c.capture_id = a.capture_id "
                        + "WHERE a.alarm_time >= ? AND a.alarm_time < ?" + channelJoin
                        + " GROUP BY a.alarm_status", args.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("byType", byType);
        result.put("byStatus", byStatus);
        return result;
    }

    /** 通道抓拍排行。 */
    public List<Map<String, Object>> rank(String start, String end) {
        LocalDate startDate = StringUtils.hasText(start) ? DateUtils.parseDate(start) : LocalDate.now();
        LocalDate endDate = StringUtils.hasText(end) ? DateUtils.parseDate(end) : LocalDate.now();
        if (startDate == null) {
            startDate = LocalDate.now();
        }
        if (endDate == null) {
            endDate = LocalDate.now();
        }
        return jdbcTemplate.queryForList(
                "SELECT channel_id, channel_name, SUM(capture_count) AS capture_count "
                        + "FROM v_daily_capture_stat WHERE stat_date >= ? AND stat_date <= ? "
                        + "GROUP BY channel_id, channel_name ORDER BY capture_count DESC LIMIT 20",
                startDate, endDate);
    }

    private long number(Object value) {
        if (value == null) {
            return 0;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return new java.math.BigDecimal(String.valueOf(value)).longValue();
        } catch (Exception e) {
            return 0;
        }
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
