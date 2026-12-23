package org.example.sensenebula.repository;

import org.example.sensenebula.model.Alarm;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 告警数据访问。
 */
public interface AlarmRepository extends JpaRepository<Alarm, Long> {
    Optional<Alarm> findByCaptureIdAndAlarmType(Long captureId, String alarmType);
}
