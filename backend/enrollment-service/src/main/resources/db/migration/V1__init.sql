CREATE TABLE enrollments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    status VARCHAR(255) NOT NULL,
    hold_expires_at DATETIME(6),
    payment_id BIGINT,
    tuition_fee DECIMAL(10,2),
    waitlist_position INT,
    cancellation_reason VARCHAR(255),
    enrolled_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6),
    version BIGINT,
    PRIMARY KEY (id)
);

CREATE INDEX idx_enrollment_student_course ON enrollments (student_id, course_id);
CREATE INDEX idx_enrollment_status ON enrollments (status);
CREATE INDEX idx_enrollment_hold_expires ON enrollments (hold_expires_at);
