package com.digitalzoo.foundation.persistence.mongo;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/** Technical migration history. Operational identities never live here. */
@Document("_platform_migrations")
public record MongoMigrationRecord(@Id String id, int version, String description, String checksum, Instant appliedAt) { }
