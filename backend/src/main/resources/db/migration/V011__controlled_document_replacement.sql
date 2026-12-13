ALTER TABLE outbox_events
 ADD COLUMN superseded_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 ADD COLUMN superseded_at DATETIME(6),
 ADD COLUMN supersede_note VARCHAR(1000),
 ADD COLUMN superseded_by_actor CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 ADD CONSTRAINT fk_outbox_replacement FOREIGN KEY(superseded_by) REFERENCES outbox_events(id),
 ADD CONSTRAINT fk_outbox_replacement_actor FOREIGN KEY(superseded_by_actor) REFERENCES users(id);
