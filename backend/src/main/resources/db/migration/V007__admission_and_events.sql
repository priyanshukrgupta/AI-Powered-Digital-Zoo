CREATE TABLE ticket_categories (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,code VARCHAR(32) NOT NULL UNIQUE,name VARCHAR(100) NOT NULL,
 description VARCHAR(500),price DECIMAL(12,2) NOT NULL,currency CHAR(3) NOT NULL,active BOOLEAN NOT NULL DEFAULT TRUE,
 version BIGINT NOT NULL DEFAULT 0,created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,CHECK(price>=0),INDEX ix_ticket_categories(active,name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE zoo_visit_days (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,visit_date DATE NOT NULL UNIQUE,capacity INT NOT NULL,reserved_count INT NOT NULL DEFAULT 0,
 booking_open BOOLEAN NOT NULL DEFAULT TRUE,booking_closes_at DATETIME(6) NOT NULL,cancellation_cutoff_at DATETIME(6) NOT NULL,
 version BIGINT NOT NULL DEFAULT 0,CHECK(capacity>0),CHECK(reserved_count>=0 AND reserved_count<=capacity),INDEX ix_visit_open(booking_open,visit_date)
) ENGINE=InnoDB;
CREATE TABLE ticket_bookings (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,reference VARCHAR(40) NOT NULL UNIQUE,
 visitor_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,visit_day_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 status VARCHAR(24) NOT NULL DEFAULT 'CONFIRMED',payment_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
 total_amount DECIMAL(12,2) NOT NULL,currency CHAR(3) NOT NULL,visitor_count INT NOT NULL,
 idempotency_key VARCHAR(120) NOT NULL,request_hash BINARY(32) NOT NULL,confirmed_at DATETIME(6) NOT NULL,cancelled_at DATETIME(6),
 UNIQUE(visitor_id,idempotency_key),FOREIGN KEY(visitor_id) REFERENCES users(id),FOREIGN KEY(visit_day_id) REFERENCES zoo_visit_days(id),
 CHECK(visitor_count>0),CHECK(total_amount>=0),CHECK(status IN('CONFIRMED','CANCELLED')),
 CHECK(payment_status IN('PENDING','PAID','NOT_REQUIRED','REFUND_PENDING','REFUNDED')),INDEX ix_booking_visitor(visitor_id,confirmed_at,id),INDEX ix_booking_day(visit_day_id,status)
) ENGINE=InnoDB;
CREATE TABLE booking_tickets (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,booking_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 category_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,category_name_snapshot VARCHAR(100) NOT NULL,unit_price DECIMAL(12,2) NOT NULL,
 status VARCHAR(16) NOT NULL DEFAULT 'ISSUED',issued_at DATETIME(6) NOT NULL,used_at DATETIME(6),signing_key_id VARCHAR(40) NOT NULL,
 FOREIGN KEY(booking_id) REFERENCES ticket_bookings(id),FOREIGN KEY(category_id) REFERENCES ticket_categories(id),
 CHECK(status IN('ISSUED','USED','CANCELLED')),CHECK(unit_price>=0),INDEX ix_booking_tickets(booking_id,status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE ticket_verifications (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,ticket_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 verified_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,attempted_at DATETIME(6) NOT NULL,result VARCHAR(24) NOT NULL,
 reason_code VARCHAR(40),operation_key VARCHAR(120) NOT NULL UNIQUE,
 accepted_ticket_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin GENERATED ALWAYS AS(CASE WHEN result='ACCEPTED' THEN ticket_id ELSE NULL END) STORED,
 UNIQUE(accepted_ticket_id),FOREIGN KEY(ticket_id) REFERENCES booking_tickets(id),FOREIGN KEY(verified_by) REFERENCES users(id),
 CHECK(result IN('ACCEPTED','REJECTED')),INDEX ix_ticket_attempts(ticket_id,attempted_at)
) ENGINE=InnoDB;
CREATE TABLE booking_payments (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,booking_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 entry_type VARCHAR(16) NOT NULL,amount DECIMAL(12,2) NOT NULL,currency CHAR(3) NOT NULL,method VARCHAR(24) NOT NULL DEFAULT 'CASH',
 external_reference VARCHAR(120),recorded_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,occurred_at DATETIME(6) NOT NULL,
 operation_key VARCHAR(120) NOT NULL UNIQUE,request_hash BINARY(32) NOT NULL,collection_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 FOREIGN KEY(booking_id) REFERENCES ticket_bookings(id),FOREIGN KEY(recorded_by) REFERENCES users(id),FOREIGN KEY(collection_id) REFERENCES booking_payments(id),
 CHECK(entry_type IN('COLLECTION','REFUND')),CHECK(method='CASH'),CHECK(amount>0),CHECK((entry_type='REFUND' AND collection_id IS NOT NULL) OR (entry_type='COLLECTION' AND collection_id IS NULL)),INDEX ix_payment_booking(booking_id,occurred_at)
) ENGINE=InnoDB;
CREATE TABLE zoo_events (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,title VARCHAR(160) NOT NULL,description TEXT NOT NULL,
 location_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,starts_at DATETIME(6) NOT NULL,ends_at DATETIME(6) NOT NULL,
 registration_closes_at DATETIME(6) NOT NULL,capacity INT NOT NULL,registered_count INT NOT NULL DEFAULT 0,status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
 version BIGINT NOT NULL DEFAULT 0,created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,
 FOREIGN KEY(location_id) REFERENCES zoo_map_locations(id),CHECK(capacity>0),CHECK(registered_count>=0 AND registered_count<=capacity),CHECK(ends_at>starts_at),CHECK(registration_closes_at<=starts_at),
 CHECK(status IN('DRAFT','PUBLISHED','CANCELLED','COMPLETED')),INDEX ix_event_status(status,starts_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE event_registrations (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,event_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 visitor_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,quantity INT NOT NULL,status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
 registered_at DATETIME(6) NOT NULL,cancelled_at DATETIME(6),UNIQUE(event_id,visitor_id),
 FOREIGN KEY(event_id) REFERENCES zoo_events(id),FOREIGN KEY(visitor_id) REFERENCES users(id),CHECK(quantity>0),CHECK(status IN('ACTIVE','CANCELLED')),INDEX ix_registration_visitor(visitor_id,registered_at)
) ENGINE=InnoDB;
