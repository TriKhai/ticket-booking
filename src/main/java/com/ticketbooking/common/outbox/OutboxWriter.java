package com.ticketbooking.common.outbox;


import java.time.Clock;
import java.sql.Timestamp;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

/**
 * Task 5.3 – ghi "việc cần làm sau" (gửi email...) vào bảng outbox_events TRONG CÙNG transaction nghiệp vụ.
 * Nghiệp vụ commit → dòng outbox chắc chắn có. Nghiệp vụ rollback → dòng outbox cũng mất → không gửi email sai.
 */
@Component
public class OutboxWriter {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final Clock clock;

    OutboxWriter(JdbcTemplate jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    /** MANDATORY: gọi ngoài transaction là bug (mất tính "cùng commit") → ném lỗi ngay. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void add(String aggregateType, UUID aggregateId, String eventType, Object payload) {
        jdbc.update("""
                INSERT INTO outbox_events (aggregate_type, aggregate_id, event_type, payload, created_at)
                VALUES (?, ?, ?, ?::jsonb, ?)""",
                aggregateType, aggregateId, eventType, json.writeValueAsString(payload),
                Timestamp.from(clock.instant()));
    }
}