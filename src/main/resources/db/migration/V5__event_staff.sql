-- Task 2.5: thêm role STAFF và bảng phân công nhân viên soát vé cho sự kiện (N:N có thêm cột)

-- CHECK viết ngay trên cột ở V1 được Postgres đặt tên tự động: <bảng>_<cột>_check
ALTER TABLE users DROP CONSTRAINT users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check
    CHECK (role IN ('CUSTOMER', 'ORGANIZER', 'STAFF', 'ADMIN'));

CREATE TABLE event_staff (
    event_id    UUID        NOT NULL REFERENCES events (id) ON DELETE CASCADE,
    user_id     UUID        NOT NULL REFERENCES users (id),
    assigned_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (event_id, user_id)
);

-- PK (event_id, user_id) không phục vụ câu hỏi "STAFF này được phân công những event nào?"
CREATE INDEX idx_event_staff_user ON event_staff (user_id);