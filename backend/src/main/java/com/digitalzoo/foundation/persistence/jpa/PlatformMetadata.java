package com.digitalzoo.foundation.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** Technical migration marker, not an animal/user/operational record. */
@Entity
@Table(name = "platform_metadata")
public class PlatformMetadata {
    @Id
    @Column(name = "metadata_key", nullable = false, length = 64)
    private String key;
    @Column(name = "metadata_value", nullable = false, length = 255)
    private String value;
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected PlatformMetadata() { }
    public String getKey() { return key; }
    public String getValue() { return value; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
