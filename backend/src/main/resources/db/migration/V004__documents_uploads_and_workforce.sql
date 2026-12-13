CREATE TABLE document_sync_states (
 aggregate_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,document_type VARCHAR(32) NOT NULL,
 source_revision BIGINT NOT NULL DEFAULT 0,applied_revision BIGINT NOT NULL DEFAULT 0,status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
 updated_at DATETIME(6) NOT NULL,PRIMARY KEY(aggregate_id,document_type),
 CHECK(document_type IN ('EDUCATION','MEDIA')),CHECK(status IN ('PENDING','SYNCED','FAILED'))
) ENGINE=InnoDB;
CREATE TABLE outbox_events (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,aggregate_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 document_type VARCHAR(32) NOT NULL,source_revision BIGINT NOT NULL,payload JSON NOT NULL,
 status VARCHAR(16) NOT NULL DEFAULT 'PENDING',attempts INT NOT NULL DEFAULT 0,next_attempt_at DATETIME(6) NOT NULL,
 lease_until DATETIME(6),lease_owner CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,last_error_code VARCHAR(64),
 created_at DATETIME(6) NOT NULL,completed_at DATETIME(6),
 UNIQUE(aggregate_id,document_type,source_revision),INDEX ix_outbox_due(status,next_attempt_at,lease_until),
 CHECK(status IN ('PENDING','PROCESSING','DELIVERED','FAILED')),CHECK(attempts>=0)
) ENGINE=InnoDB;
CREATE TABLE uploaded_files (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,kind VARCHAR(16) NOT NULL,
 storage_name VARCHAR(64) NOT NULL UNIQUE,original_name VARCHAR(180) NOT NULL,content_type VARCHAR(80) NOT NULL,
 byte_size BIGINT NOT NULL,checksum BINARY(32) NOT NULL,alt_text VARCHAR(500) NOT NULL,
 uploaded_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,active BOOLEAN NOT NULL DEFAULT TRUE,
 created_at DATETIME(6) NOT NULL,FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(uploaded_by) REFERENCES users(id),
 CHECK(kind IN ('IMAGE','MEDICAL')),CHECK(byte_size>0),INDEX ix_upload_animal(animal_id,kind,active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE staff_shifts (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,staff_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 starts_at DATETIME(6) NOT NULL,ends_at DATETIME(6) NOT NULL,notes VARCHAR(1000),created_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 FOREIGN KEY(staff_id) REFERENCES staff_profiles(id),FOREIGN KEY(created_by) REFERENCES users(id),
 CHECK(ends_at>starts_at),INDEX ix_staff_shift(staff_id,starts_at,ends_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE staff_attendance (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,shift_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 checked_in_at DATETIME(6) NOT NULL,checked_out_at DATETIME(6),recorded_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 FOREIGN KEY(shift_id) REFERENCES staff_shifts(id),FOREIGN KEY(recorded_by) REFERENCES users(id),CHECK(checked_out_at IS NULL OR checked_out_at>=checked_in_at)
) ENGINE=InnoDB;
