package org.example.sensenebula.repository;

import org.example.sensenebula.model.CaptureRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 人脸抓拍主表数据访问。
 */
public interface CaptureRecordRepository extends JpaRepository<CaptureRecord, Long> {
    Optional<CaptureRecord> findBySourceTypeAndSourceRecordId(String sourceType, String sourceRecordId);

    boolean existsBySourceTypeAndSourceRecordId(String sourceType, String sourceRecordId);
}
