CREATE TABLE payments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    enrollment_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    status VARCHAR(255) NOT NULL,
    transaction_ref VARCHAR(255) NOT NULL,
    failure_reason VARCHAR(255),
    card_last4 VARCHAR(255),
    paid_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_payments_transaction_ref UNIQUE (transaction_ref)
);

CREATE TABLE idempotency_records (
    id BIGINT NOT NULL AUTO_INCREMENT,
    idempotency_key VARCHAR(128) NOT NULL,
    response_json TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_idempotency_key UNIQUE (idempotency_key)
);

CREATE UNIQUE INDEX idx_idempotency_key ON idempotency_records (idempotency_key);
