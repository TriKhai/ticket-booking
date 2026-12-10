-- Task 2.1b: danh mục địa điểm (1:N với events) và thể loại (N:N với events)
CREATE TABLE venues (
    id       UUID PRIMARY KEY,
    name     VARCHAR(200) NOT NULL,
    address  VARCHAR(300) NOT NULL,
    city     VARCHAR(100) NOT NULL,
    capacity INT CHECK (capacity > 0)
);

CREATE TABLE categories (
    id   SMALLINT PRIMARY KEY,
    code VARCHAR(30)  NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL
);

INSERT INTO categories (id, code, name) VALUES
    (1, 'CONCERT', 'Hòa nhạc'),
    (2, 'FESTIVAL', 'Lễ hội'),
    (3, 'THEATER', 'Kịch'),
    (4, 'SPORT', 'Thể thao'),
    (5, 'WORKSHOP', 'Hội thảo');

CREATE TABLE event_categories (
    event_id    UUID     NOT NULL REFERENCES events (id) ON DELETE CASCADE,
    category_id SMALLINT NOT NULL REFERENCES categories (id),
    PRIMARY KEY (event_id, category_id)
);

-- Chưa có dữ liệu thật nên thay cột text bằng FK được luôn
ALTER TABLE events DROP COLUMN venue;
ALTER TABLE events ADD COLUMN venue_id UUID NOT NULL REFERENCES venues (id);
ALTER TABLE events ADD COLUMN poster_key VARCHAR(300); 