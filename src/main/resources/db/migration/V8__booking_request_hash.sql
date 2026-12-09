-- Task 3.3: lưu hash của body để phát hiện "cùng Idempotency-Key nhưng nội dung khác" → 422
ALTER TABLE bookings ADD COLUMN request_hash CHAR(64) NOT NULL;

-- GET /bookings/me: lọc theo user, mới nhất trước. UNIQUE(user_id, idempotency_key) lọc được
-- theo user_id nhưng không giúp sắp xếp theo created_at.
CREATE INDEX idx_bookings_user_created ON bookings (user_id, created_at DESC);