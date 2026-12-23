package org.example.sensenebula.service;

import org.example.sensenebula.dto.PageResult;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.util.DateUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 人脸抓拍查询服务。
 * 列表/详情采用只读 SQL 连接主表、明细、通道、人员和人像库，供前端直接展示。
 */
@Service
public class FaceService {

    private final JdbcTemplate jdbcTemplate;
    private final EdgeApiClient edgeApiClient;

    private static final String FROM_SQL =
            " FROM capture_record c "
                    + " JOIN face_capture_detail d ON d.capture_id = c.capture_id "
                    + " JOIN channel ch ON ch.channel_id = c.channel_id "
                    + " LEFT JOIN device cam ON cam.device_id = ch.camera_id "
                    + " LEFT JOIN face_library fl ON fl.library_id = d.face_library_id "
                    + " LEFT JOIN person p ON p.person_id = d.person_id ";

    public FaceService(JdbcTemplate jdbcTemplate, EdgeApiClient edgeApiClient) {
        this.jdbcTemplate = jdbcTemplate;
        this.edgeApiClient = edgeApiClient;
    }

    public PageResult<Map<String, Object>> list(String start, String end, Long channelId,
                                                String result, String keyword,
                                                BigDecimal minSimilarity, BigDecimal maxSimilarity,
                                                int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE c.status = 1");
        appendTimeRange(where, args, start, end);
        if (channelId != null) {
            where.append(" AND c.channel_id = ?");
            args.add(channelId);
        }
        if (StringUtils.hasText(result)) {
            where.append(" AND d.match_result = ?");
            args.add(result.trim().toUpperCase());
        }
        if (StringUtils.hasText(keyword)) {
            where.append(" AND (p.name LIKE ? OR ch.channel_name LIKE ? OR cam.device_name LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
        }
        if (minSimilarity != null) {
            where.append(" AND d.similarity >= ?");
            args.add(minSimilarity);
        }
        if (maxSimilarity != null) {
            where.append(" AND d.similarity <= ?");
            args.add(maxSimilarity);
        }

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*)" + FROM_SQL + where, Long.class, args.toArray());

        List<Object> listArgs = new ArrayList<>(args);
        listArgs.add(safeSize);
        listArgs.add((safePage - 1) * safeSize);
        String sql = "SELECT c.capture_id, c.capture_time, c.channel_id, ch.channel_name, "
                + "cam.device_name AS camera_name, c.image_url, c.trigger_type, c.quality_score, "
                + "c.source_type, c.source_record_id, d.face_library_id, fl.library_name, "
                + "d.person_id, p.name AS person_name, d.similarity, d.match_result, d.gender, "
                + "d.age_group, d.has_mask, d.has_hat, d.has_glasses, d.has_mustache, d.expression "
                + FROM_SQL + where + " ORDER BY c.capture_time DESC LIMIT ? OFFSET ?";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, listArgs.toArray());
        return new PageResult<>(rows, total == null ? 0 : total, safePage, safeSize);
    }

    public Map<String, Object> detail(Long captureId) {
        String sql = "SELECT c.capture_id, c.capture_time, c.channel_id, ch.channel_name, "
                + "cam.device_name AS camera_name, c.image_url, c.trigger_type, c.quality_score, "
                + "c.source_type, c.source_record_id, d.face_library_id, fl.library_name, "
                + "d.person_id, p.name AS person_name, p.person_no, p.photo_url, "
                + "d.similarity, d.match_result, d.gender, d.age_group, d.has_mask, d.has_hat, "
                + "d.has_glasses, d.has_mustache, d.expression "
                + FROM_SQL + " WHERE c.capture_id = ?";
        Map<String, Object> detail;
        try {
            detail = jdbcTemplate.queryForMap(sql, captureId);
        } catch (Exception e) {
            throw new BusinessException(404, "抓拍记录不存在");
        }
        detail.put("alarms", jdbcTemplate.queryForList(
                "SELECT alarm_id, alarm_type, alarm_level, alarm_time, alarm_status, handled_by, handled_at, handle_remark "
                        + "FROM alarm WHERE capture_id = ? ORDER BY alarm_id DESC", captureId));
        return detail;
    }

    /** 代理访问抓拍图：只允许访问本系统 capture_record 中已有路径。 */
    public byte[] captureImage(Long captureId) {
        Map<String, Object> row;
        try {
            row = jdbcTemplate.queryForMap("SELECT image_url FROM capture_record WHERE capture_id = ?", captureId);
        } catch (Exception e) {
            throw new BusinessException(404, "抓拍记录不存在");
        }
        Object path = row.get("image_url");
        if (path == null || !StringUtils.hasText(String.valueOf(path))) {
            throw new BusinessException(404, "该抓拍没有图片路径");
        }
        return edgeApiClient.downloadResource(String.valueOf(path));
    }

    private void appendTimeRange(StringBuilder where, List<Object> args, String start, String end) {
        if (StringUtils.hasText(start)) {
            LocalDateTime s = DateUtils.parseDateTimeOrNow(start);
            where.append(" AND c.capture_time >= ?");
            args.add(s);
        }
        if (StringUtils.hasText(end)) {
            LocalDateTime e = DateUtils.parseDateTime(end);
            if (e != null) {
                // 只传日期时按整天处理；带时间时按精确时间处理。
                if (end.trim().length() <= 10) {
                    e = e.plusDays(1);
                }
                where.append(" AND c.capture_time < ?");
                args.add(e);
            }
        }
    }
}
