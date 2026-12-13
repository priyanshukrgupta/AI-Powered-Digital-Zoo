-- Phase 2 technical marker only. Business tables arrive in their implementation phases.
CREATE TABLE platform_metadata (
    metadata_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    metadata_value VARCHAR(255) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (metadata_key)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

INSERT INTO platform_metadata (metadata_key, metadata_value)
VALUES ('foundation.phase', '2');
