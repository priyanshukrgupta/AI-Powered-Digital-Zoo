-- Additive Phase 3 identity schema; V001 metadata and all existing databases remain intact.
CREATE TABLE users (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 email VARCHAR(254) NOT NULL, email_normalized VARCHAR(254) NOT NULL,
 password_hash VARCHAR(100) NOT NULL, display_name VARCHAR(120) NOT NULL, phone VARCHAR(32),
 status VARCHAR(24) NOT NULL, security_version BIGINT NOT NULL DEFAULT 0,
 last_login_at DATETIME(6), created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
 version BIGINT NOT NULL DEFAULT 0,
 CONSTRAINT uq_users_email UNIQUE(email_normalized),
 CONSTRAINT ck_user_status CHECK(status IN ('PENDING_ACTIVATION','ACTIVE','INACTIVE')),
 INDEX ix_users_status(status), INDEX ix_users_name(display_name,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE roles (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 code VARCHAR(32) NOT NULL UNIQUE, name VARCHAR(80) NOT NULL,
 CONSTRAINT ck_role_code CHECK(code IN ('ADMIN','STAFF','VISITOR'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE permissions (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 code VARCHAR(80) NOT NULL UNIQUE, description VARCHAR(255) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE user_roles (
 user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 role_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 PRIMARY KEY(user_id,role_id), FOREIGN KEY(user_id) REFERENCES users(id), FOREIGN KEY(role_id) REFERENCES roles(id), INDEX ix_ur_role(role_id,user_id)
) ENGINE=InnoDB;
CREATE TABLE role_permissions (
 role_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 permission_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 PRIMARY KEY(role_id,permission_id), FOREIGN KEY(role_id) REFERENCES roles(id), FOREIGN KEY(permission_id) REFERENCES permissions(id)
) ENGINE=InnoDB;
CREATE TABLE user_permissions (
 user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 permission_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 PRIMARY KEY(user_id,permission_id), FOREIGN KEY(user_id) REFERENCES users(id), FOREIGN KEY(permission_id) REFERENCES permissions(id)
) ENGINE=InnoDB;
CREATE TABLE visitor_profiles (
 user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 preferred_language VARCHAR(8) NOT NULL DEFAULT 'en', accessibility_notes VARCHAR(500),
 FOREIGN KEY(user_id) REFERENCES users(id), CONSTRAINT ck_visitor_language CHECK(preferred_language IN ('en','hi','kn'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE staff_profiles (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 staff_number VARCHAR(32) NOT NULL UNIQUE, designation VARCHAR(32) NOT NULL,
 employment_start DATE NOT NULL, employment_end DATE, active BOOLEAN NOT NULL DEFAULT TRUE,
 FOREIGN KEY(user_id) REFERENCES users(id),
 CONSTRAINT ck_staff_designation CHECK(designation IN ('VETERINARIAN','ANIMAL_KEEPER','MAINTENANCE','VISITOR_GUIDE','SECURITY')),
 CONSTRAINT ck_staff_dates CHECK(employment_end IS NULL OR employment_end>=employment_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE refresh_token_families (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 created_at DATETIME(6) NOT NULL, expires_at DATETIME(6) NOT NULL, revoked_at DATETIME(6),
 FOREIGN KEY(user_id) REFERENCES users(id), INDEX ix_refresh_family_user(user_id,revoked_at)
) ENGINE=InnoDB;
CREATE TABLE refresh_tokens (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 family_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 token_hash BINARY(32) NOT NULL UNIQUE, issued_at DATETIME(6) NOT NULL,
 expires_at DATETIME(6) NOT NULL, used_at DATETIME(6), revoked_at DATETIME(6),
 FOREIGN KEY(user_id) REFERENCES users(id), FOREIGN KEY(family_id) REFERENCES refresh_token_families(id),
 INDEX ix_refresh_family(family_id), INDEX ix_refresh_expiry(expires_at)
) ENGINE=InnoDB;
CREATE TABLE account_action_tokens (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 purpose VARCHAR(24) NOT NULL, token_hash BINARY(32) NOT NULL UNIQUE,
 created_at DATETIME(6) NOT NULL, expires_at DATETIME(6) NOT NULL, consumed_at DATETIME(6),
 FOREIGN KEY(user_id) REFERENCES users(id), INDEX ix_action_user(user_id,purpose,expires_at),
 CONSTRAINT ck_action_purpose CHECK(purpose IN ('PASSWORD_RESET','STAFF_ACTIVATION'))
) ENGINE=InnoDB;
CREATE TABLE activity_logs (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 actor_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 actor_type VARCHAR(16) NOT NULL, action VARCHAR(80) NOT NULL, module VARCHAR(48) NOT NULL,
 entity_type VARCHAR(64) NOT NULL, entity_id VARCHAR(64), occurred_at DATETIME(6) NOT NULL,
 correlation_id VARCHAR(64) NOT NULL, details JSON,
 FOREIGN KEY(actor_id) REFERENCES users(id), INDEX ix_audit_time(occurred_at),
 INDEX ix_audit_actor(actor_id,occurred_at), INDEX ix_audit_entity(entity_type,entity_id,occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE auth_mail_outbox (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 recipient VARCHAR(254) NOT NULL, encrypted_payload TEXT,
 status VARCHAR(16) NOT NULL DEFAULT 'PENDING', attempts INT NOT NULL DEFAULT 0,
 created_at DATETIME(6) NOT NULL, expires_at DATETIME(6) NOT NULL, next_attempt_at DATETIME(6) NOT NULL,
 last_error_code VARCHAR(64),
 CONSTRAINT ck_mail_status CHECK(status IN ('PENDING','SENT','FAILED','EXPIRED')),
 INDEX ix_mail_due(status,next_attempt_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO roles(id,code,name) VALUES
 ('00000000-0000-4000-8000-000000000001','ADMIN','Administrator'),
 ('00000000-0000-4000-8000-000000000002','STAFF','Staff'),
 ('00000000-0000-4000-8000-000000000003','VISITOR','Visitor');
INSERT INTO permissions(id,code,description) VALUES
 (UUID(),'user.manage','Manage accounts and roles'),(UUID(),'staff.manage','Manage staff'),
 (UUID(),'animal.read','Read operational animal data'),(UUID(),'animal.write','Manage animal records'),
 (UUID(),'animal.assign','Assign animals and staff'),(UUID(),'species.write','Manage species'),
 (UUID(),'enclosure.write','Manage enclosures'),(UUID(),'maintenance.write','Manage maintenance'),
 (UUID(),'health.read','Read authorized health records'),(UUID(),'health.write','Manage authorized clinical records'),
 (UUID(),'feeding.write','Manage feeding schedules'),(UUID(),'feeding.complete','Complete assigned feeding'),
 (UUID(),'inventory.read','Read inventory'),(UUID(),'inventory.adjust','Receive and adjust inventory'),
 (UUID(),'medication.administer','Administer prescribed medication'),(UUID(),'educational.write','Edit educational content'),
 (UUID(),'document.sync.retry','Retry document delivery'),(UUID(),'booking.manage','Manage bookings'),
 (UUID(),'booking.create','Create own bookings'),(UUID(),'ticket.configure','Configure admission'),
 (UUID(),'ticket.verify','Validate admission tickets'),(UUID(),'ticket.payment.collect','Record actual collection'),
 (UUID(),'ticket.payment.refund','Record actual refund'),(UUID(),'event.manage','Manage zoo events'),
 (UUID(),'map.manage','Manage map landmarks'),(UUID(),'announcement.publish','Publish ordinary announcements'),
 (UUID(),'emergency.publish','Publish emergency alerts'),(UUID(),'sos.monitor','Monitor SOS requests'),
 (UUID(),'sos.assign','Assign SOS responses'),(UUID(),'sos.respond','Respond to assigned SOS'),
 (UUID(),'feedback.manage','Manage feedback'),(UUID(),'reports.read','View authorized reports'),(UUID(),'audit.read','Read audit trail');
INSERT INTO role_permissions(role_id,permission_id) SELECT r.id,p.id FROM roles r CROSS JOIN permissions p WHERE r.code='ADMIN';
INSERT INTO role_permissions(role_id,permission_id) SELECT r.id,p.id FROM roles r CROSS JOIN permissions p WHERE r.code='VISITOR' AND p.code='booking.create';
