package com.digitalzoo.user.persistence.jpa;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<UserEntity,String> {
    Optional<UserEntity> findByEmailNormalized(String email);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select u from UserEntity u where u.id=:id")
    Optional<UserEntity> lockById(@Param("id") String id);
}
