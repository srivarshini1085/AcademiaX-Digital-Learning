ALTER TABLE enrollments ADD COLUMN created_at DATETIME(6);

UPDATE enrollments SET created_at = enrolled_at WHERE created_at IS NULL;

CREATE TABLE enrollment_status_history (
    id BIGINT NOT NULL AUTO_INCREMENT,
    enrollment_id BIGINT NOT NULL,
    from_status VARCHAR(255),
    to_status VARCHAR(255) NOT NULL,
    reason VARCHAR(1000),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_history_enrollment FOREIGN KEY (enrollment_id) REFERENCES enrollments (id) ON DELETE CASCADE
);

INSERT INTO enrollment_status_history (enrollment_id, from_status, to_status, reason, created_at)
SELECT id, NULL, status, 'Initial status migrated from existing enrollment', COALESCE(created_at, CURRENT_TIMESTAMP(6))
FROM enrollments;

CREATE INDEX idx_history_enrollment_created ON enrollment_status_history (enrollment_id, created_at);
