-- Task 2.3: index cho tìm kiếm sự kiện và cho các khoá ngoại.
-- PostgreSQL KHÔNG tự tạo index cho cột khoá ngoại (chỉ tự tạo cho PRIMARY KEY và UNIQUE).

-- API công khai luôn lọc status = 'PUBLISHED' và sắp xếp theo starts_at
CREATE INDEX idx_events_status_starts ON events (status, starts_at);

-- Khoá ngoại: dùng khi lọc theo địa điểm / organizer, và khi xoá dòng ở bảng cha
CREATE INDEX idx_events_venue         ON events (venue_id);
CREATE INDEX idx_events_organizer     ON events (organizer_id);
CREATE INDEX idx_ticket_types_event   ON ticket_types (event_id);

-- PK (event_id, category_id) chỉ phục vụ tìm theo event_id (cột đứng đầu), không phục vụ lọc theo category
CREATE INDEX idx_event_categories_cat ON event_categories (category_id);

-- Trigram index cho title ILIKE '%từ khoá%' (B-tree không dùng được khi có % ở đầu)
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX idx_events_title_trgm ON events USING gin (title gin_trgm_ops);