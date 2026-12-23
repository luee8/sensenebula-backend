package org.example.sensenebula.repository;

import org.example.sensenebula.model.FaceCaptureDetail;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 人脸抓拍明细数据访问。
 */
public interface FaceCaptureDetailRepository extends JpaRepository<FaceCaptureDetail, Long> {
}
