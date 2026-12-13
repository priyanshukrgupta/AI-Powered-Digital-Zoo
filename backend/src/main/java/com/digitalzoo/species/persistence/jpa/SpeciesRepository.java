package com.digitalzoo.species.persistence.jpa;
public interface SpeciesRepository extends org.springframework.data.jpa.repository.JpaRepository<SpeciesEntity,String> {
 @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
 @org.springframework.data.jpa.repository.Query("select s from SpeciesEntity s where s.id=:id") java.util.Optional<SpeciesEntity> lockById(String id);
}
