CREATE TABLE zoo_map_paths (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,from_location_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 to_location_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,length_meters DECIMAL(10,2) NOT NULL,is_accessible BOOLEAN NOT NULL DEFAULT TRUE,
 active BOOLEAN NOT NULL DEFAULT TRUE,version BIGINT NOT NULL DEFAULT 0,
 FOREIGN KEY(from_location_id) REFERENCES zoo_map_locations(id),FOREIGN KEY(to_location_id) REFERENCES zoo_map_locations(id),
 UNIQUE(from_location_id,to_location_id),CHECK(from_location_id<>to_location_id),CHECK(length_meters>0)
) ENGINE=InnoDB;
CREATE TABLE notifications (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,title VARCHAR(160) NOT NULL,body TEXT NOT NULL,type VARCHAR(24) NOT NULL,
 severity VARCHAR(16) NOT NULL,audience VARCHAR(24) NOT NULL,status VARCHAR(16) NOT NULL,published_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 published_at DATETIME(6),expires_at DATETIME(6),resolved_at DATETIME(6),resolution_note VARCHAR(2000),
 animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,enclosure_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,event_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 required_permission VARCHAR(80),deduplication_key VARCHAR(180) UNIQUE,version BIGINT NOT NULL DEFAULT 1,created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,
 FOREIGN KEY(published_by) REFERENCES users(id),FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(enclosure_id) REFERENCES enclosures(id),FOREIGN KEY(event_id) REFERENCES zoo_events(id),
 CHECK(type IN('GENERAL','ANIMAL','EVENT','ENCLOSURE','EMERGENCY','TICKET','INVENTORY','FEEDING','HEALTH','SOS')),
 CHECK(severity IN('INFO','WARNING','CRITICAL')),CHECK(audience IN('PUBLIC','STAFF','ADMIN','TARGETED')),CHECK(status IN('DRAFT','PUBLISHED','WITHDRAWN')),
 INDEX ix_notification_public(audience,status,published_at,id),INDEX ix_notification_type(type,resolved_at,expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE notification_recipients (
 notification_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 scope_revision BIGINT NOT NULL,read_at DATETIME(6),delivered_at DATETIME(6),
 PRIMARY KEY(notification_id,user_id),FOREIGN KEY(notification_id) REFERENCES notifications(id),FOREIGN KEY(user_id) REFERENCES users(id),INDEX ix_notification_user(user_id,read_at,notification_id)
) ENGINE=InnoDB;
CREATE TABLE notification_deliveries (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,notification_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,revision BIGINT NOT NULL,status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
 attempts INT NOT NULL DEFAULT 0,next_attempt_at DATETIME(6) NOT NULL,lease_until DATETIME(6),lease_owner CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 last_error_code VARCHAR(64),UNIQUE(notification_id,user_id,revision),FOREIGN KEY(notification_id) REFERENCES notifications(id),FOREIGN KEY(user_id) REFERENCES users(id),
 CHECK(status IN('PENDING','PROCESSING','DELIVERED','FAILED')),INDEX ix_notification_delivery(status,next_attempt_at,lease_until)
) ENGINE=InnoDB;
CREATE TABLE notification_history (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,notification_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 actor_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,action VARCHAR(32) NOT NULL,note VARCHAR(2000),occurred_at DATETIME(6) NOT NULL,
 FOREIGN KEY(notification_id) REFERENCES notifications(id),FOREIGN KEY(actor_id) REFERENCES users(id),INDEX ix_notification_history(notification_id,occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
