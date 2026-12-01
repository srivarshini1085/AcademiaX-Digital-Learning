ALTER TABLE notifications ADD COLUMN updated_at DATETIME(6);

CREATE INDEX idx_notification_type_created ON notifications (type, created_at);
