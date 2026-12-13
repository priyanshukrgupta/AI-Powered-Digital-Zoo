package com.digitalzoo.foundation.persistence.mongo;

import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface MongoMigrationRepository extends Repository<MongoMigrationRecord, String> {
    Optional<MongoMigrationRecord> findById(String id);
}
