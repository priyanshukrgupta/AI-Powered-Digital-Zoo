package com.digitalzoo.foundation.persistence.jpa;

import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface PlatformMetadataRepository extends Repository<PlatformMetadata, String> {
    Optional<PlatformMetadata> findById(String key);
}
