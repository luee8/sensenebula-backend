package org.example.sensenebula.repository;

import org.example.sensenebula.model.FaceLibrary;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 人脸库数据访问。
 */
public interface FaceLibraryRepository extends JpaRepository<FaceLibrary, Long> {
    Optional<FaceLibrary> findByLibraryName(String libraryName);

    Optional<FaceLibrary> findFirstByExternalId(String externalId);

    List<FaceLibrary> findByStatus(Integer status);
}
