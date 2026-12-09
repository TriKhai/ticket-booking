package com.ticketbooking.common.outbox;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lấy 1 lô outbox chưa gửi, gửi từng dòng, ghi kết quả. Mỗi lô = 1 transaction.
 * FOR UPDATE SKIP LOCKED: chạy nhiều instance app cùng lúc vẫn không gửi trùng 1 dòng (giống job hết hạn Mốc 3).
 */
@Service
class OutboxProcessor {
    static final int BATCH = 50;
    static final int MAX_ATTEMPTS = 5;
    private static final Duration BASE_BACKOFF = Duration.ofSeconds(30);
    private static final Logger log = LoggerFactory.getLogger(OutboxProcessor.class);

    private final JdbcTemplate jdbc;
    private final Map<String, OutboxHandler> handlers;
    private final Clock clock;

    /** Spring tự gom MỌI bean OutboxHandler vào List → đổi thành Map theo eventType. */
    OutboxProcessor(JdbcTemplate jdbc, List<OutboxHandler> handlers, Clock clock) {
        this.jdbc = jdbc;
        this.handlers = handlers.stream().collect(Collectors.toMap(OutboxHandler::eventType, Function.identity()));
        this.clock = clock;
    }

    /** Trả số dòng đã lấy (để publisher biết còn lô tiếp không). */
    @Transactional
    int processBatch() {
        Instant now = clock.instant();
        List<OutboxMessage> batch = jdbc.query("""
                SELECT id, aggregate_id, event_type, payload::text AS payload, attempts
                  FROM outbox_events
                 WHERE published_at IS NULL AND attempts < ?
                   AND (next_attempt_at IS NULL OR next_attempt_at <= ?)
                 ORDER BY id
                 LIMIT ?
                 FOR UPDATE SKIP LOCKED""",
                (rs, i) -> new OutboxMessage(rs.getLong("id"), rs.getObject("aggregate_id", UUID.class),
                        rs.getString("event_type"), rs.getString("payload"), rs.getInt("attempts")),
                MAX_ATTEMPTS, Timestamp.from(now), BATCH);
        for (OutboxMessage m : batch) {
            process(m, now);
        }
        return batch.size();
    }

    private void process(OutboxMessage m, Instant now) {
        try {
            OutboxHandler handler = handlers.get(m.eventType());
            if (handler == null) {
                throw new IllegalStateException("Không có OutboxHandler cho " + m.eventType());
            }
            handler.handle(m);
            jdbc.update("UPDATE outbox_events SET published_at = ? WHERE id = ?", Timestamp.from(now), m.id());
        } catch (Exception e) {
            int attempts = m.attempts() + 1;
            // Backoff luỹ thừa: 30s, 1 phút, 2 phút, 4 phút... → SMTP đang sập thì không dội thêm tải.
            Instant next = now.plus(BASE_BACKOFF.multipliedBy(1L << (attempts - 1)));
            jdbc.update("UPDATE outbox_events SET attempts = ?, last_error = ?, next_attempt_at = ? WHERE id = ?",
                    attempts, truncate(e.toString()), Timestamp.from(next), m.id());
            if (attempts >= MAX_ATTEMPTS) {
                log.error("Outbox {} ({}) lỗi {} lần → dừng (dead letter): {}", m.id(), m.eventType(), attempts,
                        e.toString());
            } else {
                log.warn("Outbox {} ({}) lỗi lần {}, thử lại lúc {}: {}", m.id(), m.eventType(), attempts, next,
                        e.toString());
            }
        }
    }

    private static String truncate(String s) {
        return s.length() <= 1000 ? s : s.substring(0, 1000);
    }
}