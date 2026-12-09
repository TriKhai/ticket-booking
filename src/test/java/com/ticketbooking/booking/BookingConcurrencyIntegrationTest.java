package com.ticketbooking.booking;

import static com.ticketbooking.booking.BookingFixture.request;
import static org.assertj.core.api.Assertions.assertThat;

import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.booking.BookingFixture.SaleEvent;
import com.ticketbooking.booking.dto.HoldResult;
import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.support.MutableClock;
import com.ticketbooking.support.MutableClockConfig;
import com.ticketbooking.support.TestAuth;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Task 3.5: nhiều luồng tranh nhau thật trên Postgres thật. Gọi BookingFacade trực tiếp (không qua HTTP)
 * để 200 luồng thật sự chạm DB cùng lúc; CountDownLatch giữ mọi luồng ở vạch xuất phát.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class, MutableClockConfig.class})
class BookingConcurrencyIntegrationTest {

    private static final String HUNDRED_TICKETS = """
            [{"name":"Thường","price":500000,"totalQuantity":100,"maxPerOrder":1}]""";

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired BookingFacade facade;
    @Autowired BookingExpiryService expiry;

    private BookingFixture fx;
    private SaleEvent event;
    private UUID ticketType;

    @BeforeEach
    void setUp() throws Exception {
        fx = new BookingFixture(mvc, clock, jdbc);
        fx.resetClock();
        event = fx.onSale(auth.organizer(), fx.venue(auth.admin()), HUNDRED_TICKETS);
        ticketType = event.type("Thường");
    }

    /** Chạy tất cả task cùng lúc, trả kết quả theo thứ tự. f.get() ném lại lỗi lạ → test FAIL. */
    private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(64);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        try {
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();                                      // BẮN! cả đám cùng chạy
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoHundredUsers_hundredTickets_neverOversell() throws Exception {
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            UUID uid = fx.insertCustomer();
            tasks.add(() -> {
                try {
                    facade.hold(uid, UUID.randomUUID().toString(), request(event.id(), ticketType, 1));
                    return true;
                } catch (BusinessException e) {
                    if (e.code() == ErrorCode.SOLD_OUT) return false;
                    throw e;                                        // lỗi khác = test phải FAIL
                }
            });
        }

        List<Boolean> results = runTogether(tasks);

        assertThat(results.stream().filter(ok -> ok).count()).isEqualTo(100);
        assertThat(results.stream().filter(ok -> !ok).count()).isEqualTo(100);
        assertThat(fx.available(ticketType)).isZero();
        assertThat(fx.countBookings(event.id(), "HELD")).isEqualTo(100);
        assertThat(jdbc.queryForObject("""
                SELECT coalesce(sum(i.quantity), 0) FROM booking_items i JOIN bookings b ON b.id = i.booking_id
                 WHERE b.event_id = ?""", Integer.class, event.id())).isEqualTo(100);
    }

    @Test
    void sameKeyInParallel_oneBooking_reservedOnce() throws Exception {
        UUID uid = fx.insertCustomer();
        String key = "same-" + UUID.randomUUID();
        List<Callable<HoldResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> facade.hold(uid, key, request(event.id(), ticketType, 1)));
        }

        List<HoldResult> results = runTogether(tasks);

        Set<UUID> ids = new HashSet<>();
        results.forEach(r -> ids.add(r.booking().id()));
        assertThat(ids).hasSize(1);                                         // cả 10 nhận CÙNG 1 booking
        assertThat(results.stream().filter(HoldResult::created).count()).isEqualTo(1);
        assertThat(fx.countBookings(event.id(), "HELD")).isEqualTo(1);
        assertThat(fx.available(ticketType)).isEqualTo(99);                 // chỉ trừ 1 lần
    }

    @Test
    void expiryJobOnTwoThreads_eachBookingReleasedOnce() throws Exception {
        List<UUID> bookingIds = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            HoldResult r = facade.hold(fx.insertCustomer(), UUID.randomUUID().toString(),
                    request(event.id(), ticketType, 1));
            bookingIds.add(r.booking().id());
        }
        assertThat(fx.available(ticketType)).isEqualTo(70);
        clock.advance(Duration.ofMinutes(11));

        List<Integer> processed = runTogether(List.<Callable<Integer>>of(expiry::expireBatch, expiry::expireBatch));

        // DB dùng chung: có thể còn booking hết hạn của test khác → đếm ">= 30" và dọn nốt cho chắc.
        assertThat(processed.stream().mapToInt(Integer::intValue).sum()).isGreaterThanOrEqualTo(30);
        while (expiry.expireBatch() == BookingExpiryService.BATCH) { }
        bookingIds.forEach(id -> assertThat(fx.status(id)).isEqualTo("EXPIRED"));
        assertThat(fx.available(ticketType)).isEqualTo(100);                // mỗi booking nhả đúng 1 lần, không vượt total
        assertThat(expiry.expireBatch()).isZero();                          // chạy lại: không còn gì
    }
}
