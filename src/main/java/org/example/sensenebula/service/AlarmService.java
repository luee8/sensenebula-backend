package org.example.sensenebula.service;

import org.example.sensenebula.dto.AlarmStatusRequest;
import org.example.sensenebula.dto.PageResult;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.Alarm;
import org.example.sensenebula.repository.AlarmRepository;
import org.example.sensenebula.security.CurrentUser;
import org.example.sensenebula.util.DateUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 告警查询与处置服务。
 *
 * <p>状态机按需求实现：PENDING -> PROCESSING -> HANDLED/IGNORED，HANDLED/IGNORED 可重新打开为 PENDING。
 * PENDING 或 PROCESSING 可直接 IGNORED；不允许跳过处理中直接 HANDLED，保证处置流程有记录。</p>
 */
@Service
public class AlarmService {

    private final JdbcTemplate jdbcTemplate;
    private final AlarmRepository alarmRepository;
    private final CurrentUser currentUser;
    private final SysLogService sysLogService;

    public AlarmService(JdbcTemplate jdbcTemplate, AlarmRepository alarmRepository,
                        CurrentUser currentUser, SysLogService sysLogService) {
        this.jdbcTemplate = jdbcTemplate;
        this.alarmRepository = alarmRepository;
        this.currentUser = currentUser;
        this.sysLogService = sysLogService;
    }

    public PageResult<Map<String, Object>> list(String start, String end, Long channelId,
                                                String status, String type, String keyword,
                                                int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        if (StringUtils.hasText(start)) {
            where.append(" AND alarm_time >= ?");
            args.add(DateUtils.parseDateTimeOrNow(start));
        }
        if (StringUtils.hasText(end)) {
            LocalDateTime e = DateUtils.parseDateTime(end);
            if (e != null) {
                if (end.trim().length() <= 10) {
                    e = e.plusDays(1);
                }
                where.append(" AND alarm_time < ?");
                args.add(e);
            }
        }
        if (channelId != null) {
            where.append(" AND channel_id = ?");
            args.add(channelId);
        }
        if (StringUtils.hasText(status)) {
            where.append(" AND alarm_status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (StringUtils.hasText(type)) {
            where.append(" AND alarm_type = ?");
            args.add(type.trim().toUpperCase());
        }
        if (StringUtils.hasText(keyword)) {
            where.append(" AND (person_name LIKE ? OR channel_name LIKE ? OR handler_name LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
        }
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM v_alarm_list" + where, Long.class, args.toArray());
        List<Object> listArgs = new ArrayList<>(args);
        listArgs.add(safeSize);
        listArgs.add((safePage - 1) * safeSize);
        String sql = "SELECT alarm_id, alarm_type, alarm_level, alarm_time, alarm_status, capture_id, "
                + "capture_time, image_url, channel_id, channel_name, camera_name, person_name, "
                + "handled_by, handler_name, handled_at, handle_remark FROM v_alarm_list"
                + where + " ORDER BY alarm_time DESC LIMIT ? OFFSET ?";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, listArgs.toArray());
        return new PageResult<>(rows, total == null ? 0 : total, safePage, safeSize);
    }

    public Map<String, Object> detail(Long alarmId) {
        Map<String, Object> alarm;
        try {
            alarm = jdbcTemplate.queryForMap(
                    "SELECT a.alarm_id, a.alarm_type, a.alarm_level, a.alarm_time, a.alarm_status, "
                            + "a.capture_id, a.handled_by, a.handled_at, a.handle_remark, "
                            + "c.capture_time, c.image_url, c.channel_id, ch.channel_name, "
                            + "cam.device_name AS camera_name, p.name AS person_name, "
                            + "u.real_name AS handler_name, d.similarity, d.match_result, d.gender, "
                            + "d.age_group, d.has_mask, d.has_hat, d.has_glasses, d.has_mustache, d.expression "
                            + "FROM alarm a JOIN capture_record c ON c.capture_id = a.capture_id "
                            + "JOIN channel ch ON ch.channel_id = c.channel_id "
                            + "LEFT JOIN device cam ON cam.device_id = ch.camera_id "
                            + "LEFT JOIN face_capture_detail d ON d.capture_id = c.capture_id "
                            + "LEFT JOIN person p ON p.person_id = d.person_id "
                            + "LEFT JOIN sys_user u ON u.user_id = a.handled_by "
                            + "WHERE a.alarm_id = ?", alarmId);
        } catch (Exception e) {
            throw new BusinessException(404, "告警不存在");
        }
        alarm.put("logs", jdbcTemplate.queryForList(
                "SELECT l.log_id, l.action, l.from_status, l.to_status, l.remark, l.created_at, "
                        + "l.operator_id, u.real_name AS operator_name "
                        + "FROM alarm_log l LEFT JOIN sys_user u ON u.user_id = l.operator_id "
                        + "WHERE l.alarm_id = ? ORDER BY l.created_at ASC, l.log_id ASC", alarmId));
        return alarm;
    }

    @Transactional
    public Map<String, Object> updateStatus(Long alarmId, AlarmStatusRequest request) {
        Alarm alarm = alarmRepository.findById(alarmId)
                .orElseThrow(() -> new BusinessException(404, "告警不存在"));
        String target = request.getStatus().trim().toUpperCase();
        if (!"PROCESSING".equals(target) && !"HANDLED".equals(target)
                && !"IGNORED".equals(target) && !"PENDING".equals(target)) {
            throw new BusinessException(400, "不支持的告警状态：" + request.getStatus());
        }
        String current = alarm.getAlarmStatus();
        if (target.equals(current)) {
            throw new BusinessException(400, "告警已经是 " + current + " 状态");
        }
        boolean allowed;
        if ("PENDING".equals(current)) {
            allowed = "PROCESSING".equals(target) || "IGNORED".equals(target);
        } else if ("PROCESSING".equals(current)) {
            allowed = "HANDLED".equals(target) || "IGNORED".equals(target);
        } else if ("HANDLED".equals(current) || "IGNORED".equals(current)) {
            allowed = "PENDING".equals(target);
        } else {
            allowed = false;
        }
        if (!allowed) {
            throw new BusinessException(400, "不允许从 " + current + " 变更为 " + target);
        }
        Long userId = currentUser.requireUser().getUserId();
        alarm.setAlarmStatus(target);
        alarm.setHandleRemark(request.getRemark());
        if ("PENDING".equals(target)) {
            // 重新打开：清空处置人和处置时间，数据库 BEFORE UPDATE 触发器也会做兜底。
            alarm.setHandledBy(null);
            alarm.setHandledAt(null);
        } else {
            alarm.setHandledBy(userId);
            if ("HANDLED".equals(target)) {
                alarm.setHandledAt(LocalDateTime.now());
            }
        }
        alarmRepository.saveAndFlush(alarm);
        sysLogService.record("告警中心", "更新告警状态",
                "alarmId=" + alarmId + ", " + current + " -> " + target + ", remark=" + request.getRemark(), true);
        Map<String, Object> detail = detail(alarmId);
        return detail;
    }
}
