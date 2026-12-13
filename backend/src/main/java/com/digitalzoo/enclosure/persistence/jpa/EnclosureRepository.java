package com.digitalzoo.enclosure.persistence.jpa;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
public interface EnclosureRepository extends JpaRepository<EnclosureEntity,String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select e from EnclosureEntity e where e.id=:id") Optional<EnclosureEntity> lockById(String id);
}
