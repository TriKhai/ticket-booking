package com.ticketbooking.common.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.support.MutableClock;
import com.ticketbooking.support.MutableClockConfig;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Task 5.3: ghi cùng transaction, gửi thành công thì đánh dấu, lỗi thì backoff, quá 5 lần thì dừng. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, MutableClockConfig.class, OutboxIntegrationTest.Handlers.class})
class OutboxIntegrationTest {

    /** 2 handler giả: OK luôn thành công, FAIL luôn ném lỗi. */
    @TestConfiguration(proxyBeanMethods = false)
    static class Handlers {
        static final AtomicInteger OK_CALLS = new AtomicInteger();

        @Bean
        OutboxHandler okHandler() {
            return new OutboxHandler() {
                public String eventType() { return "TEST_OK"; }
                public void handle(OutboxMessage m) { OK_CALLS.incrementAndGet(); }
            };
        }

        @Bean
        OutboxHandler failingHandler() {
            return new OutboxHandler() {
                public String eventType() { return "TEST_FAIL"; }
                public void handle(OutboxMessage m) { throw new IllegalStateException("SMTP sập"); }
            };
        }
    }

    @Autowired OutboxWriter writer;
    @Autowired OutboxProcessor processor;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;
    @Autowired MutableClock clock;

    @BeforeEach
    void setUp() {
        clock.setInstant(Instant.now());
    }

    private long write(String type) {
        UUID aggregate = UUID.randomUUID();
        tx.executeWithoutResult(s -> writer.add("TEST", aggregate, type, Map.of("hello", "world")));
        return jdbc.queryForObject("SELECT id FROM outbox_events WHERE aggregate_id = ?", Long.class, aggregate);
    }

    private Map<String, Object> row(long id) {
        return jdbc.queryForMap("SELECT published_at, attempts, last_error, payload::text AS payload FROM outbox_events WHERE id = ?", id);
    }

    @Test
    void rolledBackBusiness_leavesNoOutboxRow() {
        UUID aggregate = UUID.randomUUID();
        tx.executeWithoutResult(s -> {
            writer.add("TEST", aggregate, "TEST_OK", Map.of());
            s.setRollbackOnly();                                       // nghiệp vụ thất bại
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE aggregate_id = ?", Integer.class,
                aggregate)).isZero();
    }

    @Test
    void success_markedPublished_notSentTwice() {
        long id = write("TEST_OK");
        int before = Handlers.OK_CALLS.get();

        processor.processBatch();
        processor.processBatch();

        assertThat(row(id).get("published_at")).isNotNull();
        assertThat((String) row(id).get("payload")).contains("\"hello\"");
        assertThat(Handlers.OK_CALLS.get() - before).isEqualTo(1);
    }

    @Test
    void failure_backoff_thenDeadLetterAfter5() {
        long id = write("TEST_FAIL");

        processor.processBatch();
        assertThat(row(id).get("attempts")).isEqualTo(1);
        assertThat((String) row(id).get("last_error")).contains("SMTP sập");

        processor.processBatch();                                       // chưa tới giờ hẹn → không thử
        assertThat(row(id).get("attempts")).isEqualTo(1);

        for (int i = 0; i < 10; i++) {                                  // tua đủ xa cho mọi lần backoff
            clock.advance(Duration.ofHours(1));
            processor.processBatch();
        }
        assertThat(row(id).get("attempts")).isEqualTo(OutboxProcessor.MAX_ATTEMPTS);   // dừng ở 5
        assertThat(row(id).get("published_at")).isNull();
    }

    @Test
    void writeOutsideTransaction_rejected() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> writer.add("TEST", UUID.randomUUID(), "TEST_OK", Map.of()))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
    }
}
