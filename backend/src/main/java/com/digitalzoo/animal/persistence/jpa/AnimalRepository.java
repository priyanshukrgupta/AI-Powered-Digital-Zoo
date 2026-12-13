package com.digitalzoo.animal.persistence.jpa;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
public interface AnimalRepository extends JpaRepository<AnimalEntity,String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select a from AnimalEntity a where a.id=:id") Optional<AnimalEntity> lockById(String id);
}
