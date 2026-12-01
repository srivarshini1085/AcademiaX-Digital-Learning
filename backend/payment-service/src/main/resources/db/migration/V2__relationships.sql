ALTER TABLE payments ADD COLUMN updated_at DATETIME(6);
ALTER TABLE idempotency_records ADD COLUMN updated_at DATETIME(6);

CREATE TABLE refunds (
    id BIGINT NOT NULL AUTO_INCREMENT,
    payment_id BIGINT NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    refund_reference VARCHAR(64) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_refund_reference UNIQUE (refund_reference),
    CONSTRAINT fk_refund_payment FOREIGN KEY (payment_id) REFERENCES payments (id) ON DELETE CASCADE
);

CREATE INDEX idx_refund_payment ON refunds (payment_id);
