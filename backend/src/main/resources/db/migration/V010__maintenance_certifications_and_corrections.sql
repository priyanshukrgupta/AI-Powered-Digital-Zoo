CREATE TABLE staff_certifications (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,staff_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 title VARCHAR(160) NOT NULL,issuer VARCHAR(160) NOT NULL,issued_on DATE NOT NULL,expires_on DATE,
 version BIGINT NOT NULL DEFAULT 0,created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,
 FOREIGN KEY(staff_id) REFERENCES staff_profiles(id),CHECK(expires_on IS NULL OR expires_on>=issued_on),INDEX ix_staff_cert_expiry(staff_id,expires_on)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE enclosure_maintenance (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,enclosure_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 assigned_staff_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,title VARCHAR(160) NOT NULL,details TEXT,due_at DATETIME(6) NOT NULL,
 status VARCHAR(24) NOT NULL DEFAULT 'OPEN',completed_at DATETIME(6),completion_notes TEXT,version BIGINT NOT NULL DEFAULT 0,
 created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,
 FOREIGN KEY(enclosure_id) REFERENCES enclosures(id),FOREIGN KEY(assigned_staff_id) REFERENCES staff_profiles(id),
 CHECK(status IN('OPEN','IN_PROGRESS','COMPLETED','CANCELLED')),INDEX ix_maintenance_enclosure(enclosure_id,due_at),INDEX ix_maintenance_tasks(assigned_staff_id,status,due_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
ALTER TABLE staff_shifts ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE staff_attendance ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
