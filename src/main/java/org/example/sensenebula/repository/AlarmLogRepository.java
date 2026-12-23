package org.example.sensenebula.repository;

import org.example.sensenebula.model.AlarmLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 告警处置日志数据访问。
 */
public interface AlarmLogRepository extends JpaRepository<AlarmLog, Long> {
    List<AlarmLog> findByAlarmIdOrderByCreatedAtAsc(Long alarmId);
}
