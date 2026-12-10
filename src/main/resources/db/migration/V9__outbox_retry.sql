-- Task 5.3: gửi lại khi lỗi (retry có backoff), quá 5 lần thì dừng (dead letter).
ALTER TABLE outbox_events ADD COLUMN attempts        INT NOT NULL DEFAULT 0;
ALTER TABLE outbox_events ADD COLUMN last_error      TEXT;
ALTER TABLE outbox_events ADD COLUMN next_attempt_at TIMESTAMPTZ;

-- Job chỉ quét dòng chưa gửi và chưa "chết" → partial index nhỏ, quét nhanh dù bảng có triệu dòng đã gửi.
DROP INDEX idx_outbox_unpublished;
CREATE INDEX idx_outbox_pending ON outbox_events (id) WHERE published_at IS NULL AND attempts < 5;