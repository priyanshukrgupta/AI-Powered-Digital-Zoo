package com.digitalzoo.user.persistence.jpa;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;

public interface RoleRepository extends JpaRepository<RoleEntity,String> {
    Optional<RoleEntity> findByCode(String code);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select r from RoleEntity r where r.code='ADMIN'")
    RoleEntity lockAdministration();
}
