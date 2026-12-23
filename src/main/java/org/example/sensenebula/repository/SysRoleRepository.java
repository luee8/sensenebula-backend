package org.example.sensenebula.repository;

import org.example.sensenebula.model.SysRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 系统角色数据访问。
 */
public interface SysRoleRepository extends JpaRepository<SysRole, Long> {
    Optional<SysRole> findByRoleCode(String roleCode);
}
