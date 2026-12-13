CREATE TABLE sos_requests (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,reference VARCHAR(40) NOT NULL UNIQUE,
 visitor_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,category VARCHAR(32) NOT NULL,
 location_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,location_details VARCHAR(500),x DECIMAL(6,3),y DECIMAL(6,3),description TEXT NOT NULL,
 status VARCHAR(24) NOT NULL DEFAULT 'SUBMITTED',submitted_at DATETIME(6) NOT NULL,resolved_at DATETIME(6),closed_at DATETIME(6),
 operation_key VARCHAR(120) NOT NULL,request_hash BINARY(32) NOT NULL,version BIGINT NOT NULL DEFAULT 0,
 FOREIGN KEY(visitor_id) REFERENCES users(id),FOREIGN KEY(location_id) REFERENCES zoo_map_locations(id),UNIQUE(visitor_id,operation_key),
 CHECK(category IN('MEDICAL','LOST_PERSON','ANIMAL_SAFETY','SECURITY','OTHER')),
 CHECK(status IN('SUBMITTED','ACKNOWLEDGED','ASSIGNED','IN_PROGRESS','RESOLVED','CLOSED')),
 CHECK((x IS NULL AND y IS NULL) OR (x IS NOT NULL AND y IS NOT NULL AND x BETWEEN 0 AND 100 AND y BETWEEN 0 AND 100)),
 INDEX ix_sos_queue(status,submitted_at,id),INDEX ix_sos_visitor(visitor_id,submitted_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE sos_assignments (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,sos_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 staff_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,assigned_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 assigned_at DATETIME(6) NOT NULL,ended_at DATETIME(6),end_reason VARCHAR(1000),
 active_sos_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin GENERATED ALWAYS AS(CASE WHEN ended_at IS NULL THEN sos_id ELSE NULL END) STORED,
 UNIQUE(active_sos_id),FOREIGN KEY(sos_id) REFERENCES sos_requests(id),FOREIGN KEY(staff_id) REFERENCES staff_profiles(id),FOREIGN KEY(assigned_by) REFERENCES users(id),
 INDEX ix_sos_staff(staff_id,ended_at,assigned_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE sos_response_records (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,sos_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 assignment_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,actor_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 previous_status VARCHAR(24),new_status VARCHAR(24) NOT NULL,note TEXT NOT NULL,occurred_at DATETIME(6) NOT NULL,
 operation_key VARCHAR(120) NOT NULL,request_hash BINARY(32) NOT NULL,UNIQUE(sos_id,operation_key),
 FOREIGN KEY(sos_id) REFERENCES sos_requests(id),FOREIGN KEY(assignment_id) REFERENCES sos_assignments(id),FOREIGN KEY(actor_id) REFERENCES users(id),INDEX ix_sos_history(sos_id,occurred_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE visitor_feedback (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,visitor_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 booking_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,category VARCHAR(32) NOT NULL,rating INT NOT NULL,comments TEXT NOT NULL,
 submitted_at DATETIME(6) NOT NULL,moderation_status VARCHAR(24) NOT NULL DEFAULT 'OPEN',response_text TEXT,
 responded_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,responded_at DATETIME(6),version BIGINT NOT NULL DEFAULT 0,
 FOREIGN KEY(visitor_id) REFERENCES users(id),FOREIGN KEY(booking_id) REFERENCES ticket_bookings(id),FOREIGN KEY(responded_by) REFERENCES users(id),
 CHECK(rating BETWEEN 1 AND 5),CHECK(category IN('GENERAL','ANIMAL_CARE','STAFF','FACILITIES','TICKETING','SAFETY','OTHER')),
 CHECK(moderation_status IN('OPEN','IN_REVIEW','RESOLVED')),INDEX ix_feedback_visitor(visitor_id,submitted_at,id),INDEX ix_feedback_status(moderation_status,submitted_at,id),INDEX ix_feedback_category(category,submitted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
