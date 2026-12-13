package com.digitalzoo.common;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@MappedSuperclass
public abstract class MutableEntity {
    @Id @Column(length=36,columnDefinition="char(36)") public String id=UUID.randomUUID().toString();
    @Version public long version;
    @Column(nullable=false,updatable=false) public Instant createdAt=Instant.now();
    @Column(nullable=false) public Instant updatedAt=Instant.now();
    @PreUpdate protected void beforeUpdate() { updatedAt=Instant.now(); }
}
