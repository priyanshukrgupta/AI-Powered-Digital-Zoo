ALTER TABLE animals
 ADD COLUMN origin_country VARCHAR(80),
 ADD COLUMN reference_asset VARCHAR(16),
 ADD CONSTRAINT ck_animal_reference_asset CHECK(reference_asset IS NULL OR reference_asset IN ('lion','elephant','parrot'));

CREATE TABLE animal_videos (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 title VARCHAR(180) NOT NULL,storage_name VARCHAR(64) NOT NULL UNIQUE,
 content_type VARCHAR(40) NOT NULL,byte_size BIGINT NOT NULL,checksum BINARY(32) NOT NULL,
 uploaded_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 active BOOLEAN NOT NULL DEFAULT TRUE,created_at DATETIME(6) NOT NULL,
 FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(uploaded_by) REFERENCES users(id),
 CHECK(content_type IN ('video/mp4','video/webm')),CHECK(byte_size BETWEEN 1 AND 26214400),
 INDEX ix_video_animal(animal_id,active,created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE animal_favourites (
 user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 created_at DATETIME(6) NOT NULL,
 PRIMARY KEY(user_id,animal_id),FOREIGN KEY(user_id) REFERENCES users(id),FOREIGN KEY(animal_id) REFERENCES animals(id)
) ENGINE=InnoDB;

CREATE TABLE animal_profile_visits (
 user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 visit_date DATE NOT NULL,created_at DATETIME(6) NOT NULL,
 PRIMARY KEY(user_id,animal_id,visit_date),FOREIGN KEY(user_id) REFERENCES users(id),FOREIGN KEY(animal_id) REFERENCES animals(id),
 INDEX ix_profile_visit_animal(animal_id,visit_date)
) ENGINE=InnoDB;

CREATE TABLE animal_adoptions (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 visitor_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 adopter_name VARCHAR(120) NOT NULL,adopter_email VARCHAR(254) NOT NULL,
 status VARCHAR(16) NOT NULL DEFAULT 'PENDING',duration_months INT NOT NULL,
 support_amount DECIMAL(12,2) NOT NULL DEFAULT 0,currency CHAR(3) NOT NULL,
 notes VARCHAR(1000),review_note VARCHAR(1000),
 certificate_number VARCHAR(48) UNIQUE,starts_on DATE,ends_on DATE,
 reviewed_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,reviewed_at DATETIME(6),
 created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,version BIGINT NOT NULL DEFAULT 0,
 operation_key VARCHAR(120) NOT NULL,request_hash BINARY(32) NOT NULL,
 FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(visitor_id) REFERENCES users(id),FOREIGN KEY(reviewed_by) REFERENCES users(id),
 CHECK(status IN ('PENDING','ACTIVE','REJECTED','CANCELLED','COMPLETED')),
 CHECK(duration_months BETWEEN 1 AND 36),CHECK(support_amount>=0),
 UNIQUE(visitor_id,operation_key),INDEX ix_adoption_visitor(visitor_id,created_at),INDEX ix_adoption_animal(animal_id,status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE adoption_payments (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 adoption_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 entry_type VARCHAR(16) NOT NULL,amount DECIMAL(12,2) NOT NULL,currency CHAR(3) NOT NULL,
 collection_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 recorded_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,occurred_at DATETIME(6) NOT NULL,
 operation_key VARCHAR(120) NOT NULL,request_hash BINARY(32) NOT NULL,
 FOREIGN KEY(adoption_id) REFERENCES animal_adoptions(id),FOREIGN KEY(collection_id) REFERENCES adoption_payments(id),FOREIGN KEY(recorded_by) REFERENCES users(id),
 CHECK(entry_type IN ('COLLECTION','REFUND')),CHECK(amount>0),
 CHECK((entry_type='COLLECTION' AND collection_id IS NULL) OR (entry_type='REFUND' AND collection_id IS NOT NULL)),
 UNIQUE(adoption_id,operation_key),INDEX ix_adoption_cash(adoption_id,occurred_at)
) ENGINE=InnoDB;

INSERT INTO permissions(id,code,description) VALUES(UUID(),'adoption.manage','Review symbolic animal adoptions and record actual cash');
INSERT INTO role_permissions(role_id,permission_id)
 SELECT r.id,p.id FROM roles r CROSS JOIN permissions p WHERE r.code='ADMIN' AND p.code='adoption.manage';
