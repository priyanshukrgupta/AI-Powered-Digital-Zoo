CREATE TABLE IF NOT EXISTS species (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 species_code VARCHAR(32) NOT NULL UNIQUE, common_name VARCHAR(120) NOT NULL,
 scientific_name VARCHAR(180) NOT NULL UNIQUE, category VARCHAR(32) NOT NULL,
 diet_type VARCHAR(32) NOT NULL, conservation_status VARCHAR(32) NOT NULL,
 description TEXT, active BOOLEAN NOT NULL DEFAULT TRUE, is_demo BOOLEAN NOT NULL DEFAULT FALSE,
 created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,version BIGINT NOT NULL DEFAULT 0,
 INDEX ix_species_category(category,active),INDEX ix_species_name(common_name,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE zoo_map_locations (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 code VARCHAR(32) NOT NULL UNIQUE,name VARCHAR(120) NOT NULL,kind VARCHAR(32) NOT NULL,
 x DECIMAL(6,3) NOT NULL,y DECIMAL(6,3) NOT NULL,description TEXT,
 is_accessible BOOLEAN NOT NULL DEFAULT TRUE,active BOOLEAN NOT NULL DEFAULT TRUE,
 version BIGINT NOT NULL DEFAULT 0,created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,
 CONSTRAINT ck_map_coords CHECK(x BETWEEN 0 AND 100 AND y BETWEEN 0 AND 100),
 CONSTRAINT ck_map_kind CHECK(kind IN ('ENTRANCE','EXIT','ENCLOSURE','TOILET','FOOD','FIRST_AID','INFO','OTHER')),
 INDEX ix_map_kind(kind,active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE enclosures (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 code VARCHAR(32) NOT NULL UNIQUE,name VARCHAR(120) NOT NULL,enclosure_type VARCHAR(40) NOT NULL,
 location_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 max_capacity INT NOT NULL,habitat_description TEXT NOT NULL,environment_requirements TEXT,
 maintenance_status VARCHAR(24) NOT NULL DEFAULT 'OPEN',active BOOLEAN NOT NULL DEFAULT TRUE,is_demo BOOLEAN NOT NULL DEFAULT FALSE,
 created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,version BIGINT NOT NULL DEFAULT 0,
 FOREIGN KEY(location_id) REFERENCES zoo_map_locations(id),
 CONSTRAINT ck_enclosure_capacity CHECK(max_capacity>0),
 CONSTRAINT ck_enclosure_status CHECK(maintenance_status IN ('OPEN','RESTRICTED','CLOSED')),
 INDEX ix_enclosure_state(active,maintenance_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE enclosure_species_rules (
 enclosure_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 species_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 PRIMARY KEY(enclosure_id,species_id),FOREIGN KEY(enclosure_id) REFERENCES enclosures(id),FOREIGN KEY(species_id) REFERENCES species(id),
 INDEX ix_rules_species(species_id,enclosure_id)
) ENGINE=InnoDB;
CREATE TABLE animals (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 animal_code VARCHAR(32) NOT NULL UNIQUE,name VARCHAR(120) NOT NULL,
 species_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 gender VARCHAR(16) NOT NULL,birth_date DATE,estimated_birth_year INT,
 origin VARCHAR(255),diet_notes TEXT,registration_date DATE NOT NULL,operational_description TEXT,
 health_status VARCHAR(24) NOT NULL DEFAULT 'HEALTHY',lifecycle_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
 archived_at DATETIME(6),is_demo BOOLEAN NOT NULL DEFAULT FALSE,
 created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,version BIGINT NOT NULL DEFAULT 0,
 FOREIGN KEY(species_id) REFERENCES species(id),
 CONSTRAINT ck_animal_gender CHECK(gender IN ('MALE','FEMALE','UNKNOWN')),
 CONSTRAINT ck_animal_birth CHECK(birth_date IS NULL OR estimated_birth_year IS NULL),
 CONSTRAINT ck_animal_health CHECK(health_status IN ('HEALTHY','UNDER_OBSERVATION','ILL','QUARANTINED','RECOVERING')),
 CONSTRAINT ck_animal_lifecycle CHECK(lifecycle_status IN ('ACTIVE','ARCHIVED','DECEASED')),
 INDEX ix_animals_species(species_id,lifecycle_status,id),INDEX ix_animals_name(name,id),INDEX ix_animals_health(health_status,lifecycle_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE animal_enclosure_history (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 enclosure_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 entered_at DATETIME(6) NOT NULL,exited_at DATETIME(6),reason VARCHAR(500) NOT NULL,
 moved_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 operation_key VARCHAR(120) NOT NULL,request_hash BINARY(32) NOT NULL,
 active_animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin GENERATED ALWAYS AS (CASE WHEN exited_at IS NULL THEN animal_id ELSE NULL END) STORED,
 UNIQUE(active_animal_id),UNIQUE(animal_id,operation_key),
 FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(enclosure_id) REFERENCES enclosures(id),FOREIGN KEY(moved_by) REFERENCES users(id),
 CONSTRAINT ck_movement_dates CHECK(exited_at IS NULL OR exited_at>=entered_at),
 INDEX ix_placement_enclosure(enclosure_id,exited_at,animal_id),INDEX ix_placement_history(animal_id,entered_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE staff_assignments (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 staff_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 enclosure_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 assignment_type VARCHAR(32) NOT NULL,is_primary BOOLEAN NOT NULL DEFAULT FALSE,
 starts_at DATETIME(6) NOT NULL,ends_at DATETIME(6),
 assigned_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 active_target VARCHAR(110) GENERATED ALWAYS AS (CASE WHEN ends_at IS NULL THEN CONCAT(staff_id,':',COALESCE(animal_id,enclosure_id),':',assignment_type) ELSE NULL END) STORED,
 primary_keeper CHAR(36) CHARACTER SET ascii COLLATE ascii_bin GENERATED ALWAYS AS (CASE WHEN ends_at IS NULL AND is_primary=TRUE AND assignment_type='KEEPER' THEN animal_id ELSE NULL END) STORED,
 UNIQUE(active_target),UNIQUE(primary_keeper),
 FOREIGN KEY(staff_id) REFERENCES staff_profiles(id),FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(enclosure_id) REFERENCES enclosures(id),FOREIGN KEY(assigned_by) REFERENCES users(id),
 CONSTRAINT ck_assignment_target CHECK((animal_id IS NOT NULL AND enclosure_id IS NULL) OR (animal_id IS NULL AND enclosure_id IS NOT NULL)),
 CONSTRAINT ck_assignment_type CHECK(assignment_type IN ('KEEPER','VETERINARIAN','MAINTENANCE','GUIDE','SECURITY')),
 CONSTRAINT ck_assignment_primary CHECK(is_primary=FALSE OR (animal_id IS NOT NULL AND assignment_type='KEEPER')),
 CONSTRAINT ck_assignment_dates CHECK(ends_at IS NULL OR ends_at>=starts_at),
 INDEX ix_staff_assignments(staff_id,ends_at),INDEX ix_animal_assignments(animal_id,ends_at),INDEX ix_enclosure_assignments(enclosure_id,ends_at)
) ENGINE=InnoDB;
