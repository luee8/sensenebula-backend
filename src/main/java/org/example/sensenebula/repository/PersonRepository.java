package org.example.sensenebula.repository;

import org.example.sensenebula.model.Person;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 人员数据访问。
 */
public interface PersonRepository extends JpaRepository<Person, Long> {
    Optional<Person> findByLibraryIdAndPersonNo(Long libraryId, String personNo);

    Optional<Person> findFirstByExternalId(String externalId);

    Optional<Person> findFirstByLibraryIdAndExternalId(Long libraryId, String externalId);

    List<Person> findByLibraryId(Long libraryId);

    List<Person> findByLibraryIdAndStatus(Long libraryId, Integer status);
}
