-- Additive delivery metadata. Existing accounts, tokens and mail history remain.
ALTER TABLE account_action_tokens
 ADD COLUMN activated_at DATETIME(6) NULL,
 ADD INDEX ix_action_latest(user_id,purpose,created_at,id);

ALTER TABLE auth_mail_outbox
 ADD COLUMN action_token_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
 ADD COLUMN delivery_channel VARCHAR(16) NULL,
 ADD COLUMN delivered_at DATETIME(6) NULL,
 ADD COLUMN lease_token CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
 ADD COLUMN lease_until DATETIME(6) NULL,
 ADD CONSTRAINT uq_mail_action UNIQUE(action_token_id),
 ADD CONSTRAINT fk_mail_action FOREIGN KEY(action_token_id) REFERENCES account_action_tokens(id),
 ADD CONSTRAINT ck_mail_channel CHECK(delivery_channel IN ('SMTP','LOCAL_FILE'));

-- Historical rows deliberately remain untracked: a former file write must not
-- be reclassified as an SMTP acknowledgement or sent externally on migration.
