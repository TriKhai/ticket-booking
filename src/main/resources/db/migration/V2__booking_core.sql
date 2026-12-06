-- Lược đồ lõi cho đặt vé. Entity Java cho các bảng này sẽ viết dần theo roadmap (README).
-- Ràng buộc đặt ngay ở DB: dù code có bug, DB vẫn không cho bán lố hay tạo 2 vé cho 1 giao dịch.

CREATE TABLE events (
    id             UUID PRIMARY KEY,
    organizer_id   UUID         NOT NULL REFERENCES users (id),
    title          VARCHAR(200) NOT NULL,
    description    TEXT,
    venue          VARCHAR(200) NOT NULL,
    starts_at      TIMESTAMPTZ  NOT NULL,
    sale_starts_at TIMESTAMPTZ  NOT NULL,
    sale_ends_at   TIMESTAMPTZ  NOT NULL,
    status         VARCHAR(20)  NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED', 'CANCELLED')),
    version        BIGINT       NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    CHECK (sale_starts_at < sale_ends_at AND sale_ends_at <= starts_at)
);

CREATE TABLE ticket_types (
    id                 UUID PRIMARY KEY,
    event_id           UUID          NOT NULL REFERENCES events (id),
    name               VARCHAR(100)  NOT NULL,
    price              NUMERIC(12, 0) NOT NULL CHECK (price >= 0),          -- VND
    total_quantity     INT           NOT NULL CHECK (total_quantity > 0),
    available_quantity INT           NOT NULL,
    max_per_order      INT           NOT NULL DEFAULT 4 CHECK (max_per_order > 0),
    version            BIGINT        NOT NULL DEFAULT 0,
    CHECK (available_quantity BETWEEN 0 AND total_quantity),               -- chặn bán lố ở tầng DB
    UNIQUE (event_id, name)
);

CREATE TABLE bookings (
    id              UUID PRIMARY KEY,
    user_id         UUID           NOT NULL REFERENCES users (id),
    event_id        UUID           NOT NULL REFERENCES events (id),
    status          VARCHAR(20)    NOT NULL CHECK (status IN ('HELD', 'PAID', 'EXPIRED', 'CANCELLED', 'REFUNDED')),
    total_amount    NUMERIC(12, 0) NOT NULL CHECK (total_amount >= 0),     -- server tự tính, không nhận từ client
    hold_expires_at TIMESTAMPTZ    NOT NULL,
    idempotency_key VARCHAR(64)    NOT NULL,
    version         BIGINT         NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ    NOT NULL,
    updated_at      TIMESTAMPTZ    NOT NULL,
    UNIQUE (user_id, idempotency_key)                                       -- bấm "Đặt vé" 2 lần vẫn chỉ 1 booking
);

CREATE INDEX idx_bookings_held_expiry ON bookings (hold_expires_at) WHERE status = 'HELD';

CREATE TABLE booking_items (
    booking_id     UUID           NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    ticket_type_id UUID           NOT NULL REFERENCES ticket_types (id),
    quantity       INT            NOT NULL CHECK (quantity > 0),
    unit_price     NUMERIC(12, 0) NOT NULL CHECK (unit_price >= 0),         -- giá chốt tại thời điểm giữ chỗ
    PRIMARY KEY (booking_id, ticket_type_id)
);

CREATE TABLE payments (
    id              UUID PRIMARY KEY,
    booking_id      UUID           NOT NULL REFERENCES bookings (id),
    provider        VARCHAR(20)    NOT NULL,
    provider_txn_id VARCHAR(100)   NOT NULL,
    amount          NUMERIC(12, 0) NOT NULL,
    status          VARCHAR(20)    NOT NULL CHECK (status IN ('SUCCEEDED', 'FAILED', 'REFUNDED')),
    raw_payload     JSONB          NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL,
    UNIQUE (provider, provider_txn_id)                                      -- webhook gọi lại nhiều lần vẫn idempotent
);

CREATE TABLE tickets (
    id             UUID PRIMARY KEY,
    booking_id     UUID        NOT NULL REFERENCES bookings (id),
    ticket_type_id UUID        NOT NULL REFERENCES ticket_types (id),
    code           VARCHAR(64) NOT NULL UNIQUE,                             -- nội dung QR (ký HMAC)
    status         VARCHAR(20) NOT NULL CHECK (status IN ('ISSUED', 'CHECKED_IN', 'VOIDED')),
    checked_in_at  TIMESTAMPTZ,
    created_at     TIMESTAMPTZ NOT NULL
);

-- Transactional outbox: ghi cùng transaction với nghiệp vụ, job nền đọc và gửi email/đẩy queue.
CREATE TABLE outbox_events (
    id             BIGSERIAL PRIMARY KEY,
    aggregate_type VARCHAR(50)  NOT NULL,
    aggregate_id   UUID         NOT NULL,
    event_type     VARCHAR(100) NOT NULL,
    payload        JSONB        NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,
    published_at   TIMESTAMPTZ
);

CREATE INDEX idx_outbox_unpublished ON outbox_events (id) WHERE published_at IS NULL;
