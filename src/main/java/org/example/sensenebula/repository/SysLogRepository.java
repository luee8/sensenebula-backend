package org.example.sensenebula.repository;

import org.example.sensenebula.model.SysLog;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 系统操作日志数据访问。
 */
public interface SysLogRepository extends JpaRepository<SysLog, Long> {
}
