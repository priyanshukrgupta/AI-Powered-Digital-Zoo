package com.digitalzoo.user.persistence.jpa;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PermissionRepository extends JpaRepository<PermissionEntity,String> {
    List<PermissionEntity> findByCodeIn(java.util.Collection<String> codes);
}
