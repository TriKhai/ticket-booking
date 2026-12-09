package com.ticketbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.booking.BookingTestHooks;
import com.ticketbooking.support.MutableClock;
import com.ticketbooking.support.MutableClockConfig;
import com.ticketbooking.support.TestAuth;
import com.ticketbooking.support.TestAuth.TestUser;
import com.ticketbooking.support.TestEvents;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Mốc 4 – test cả luồng thanh toán KHÔNG cần VNPay thật: test tự ký callback bằng hash-secret của
 * application-test.yml, đúng thuật toán VnpaySigner → đi qua code kiểm chữ ký THẬT (không giả lập).
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class, MutableClockConfig.class, BookingTestHooks.class})
class PaymentIntegrationTest {

    private static final String SECRET = "TEST_HASH_SECRET_ONLY_FOR_TESTS";
    private static final String IPN = "/api/v1/payments/vnpay/ipn";

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired BookingTestHooks hooks;

    private TestEvents events;
    private TestUser organizer;
    private TestUser customer;
    private String venueId;

    @BeforeEach
    void setUp() throws Exception {
        clock.setInstant(Instant.now());                    // đồng hồ dùng chung cả context → luôn đặt lại
        events = new TestEvents(mvc);
        organizer = auth.organizer();
        customer = auth.customer();
        venueId = events.venue(auth.admin().bearer(), "Nhà hát " + UUID.randomUUID());
    }

    // ---------- helper ----------

    /** Event đang mở bán, 1 hạng vé (giá 500.000đ). Trả [eventId, ticketTypeId]. */
    private String[] onSaleEvent(int totalQuantity) throws Exception {
        String body = events.create(organizer.bearer(), TestEvents.eventJson("Show " + UUID.randomUUID(), venueId,
                "[1]", """
                        [{"name":"Thường","price":500000,"totalQuantity":%d,"maxPerOrder":4}]""".formatted(totalQuantity)));
        String eventId = JsonPath.read(body, "$.id");
        events.publish(organizer.bearer(), eventId);
        clock.advance(Duration.ofDays(2));                   // qua giờ mở bán (+1 ngày)
        return new String[] {eventId, JsonPath.read(body, "$.ticketTypes[0].id")};
    }

    private UUID hold(TestUser user, String[] event, int qty) throws Exception {
        String res = mvc.perform(post("/api/v1/bookings").header("Authorization", user.bearer())
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":"%s","items":[{"ticketTypeId":"%s","quantity":%d}]}
                                """.formatted(event[0], event[1], qty)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(res, "$.id"));
    }

    /** Tham số giống hệt VNPay gửi về IPN, đã ký bằng secret của test. */
    private static Map<String, String> ipnParams(UUID bookingId, long amountVnd, String txnNo, String responseCode) {
        Map<String, String> p = new HashMap<>();
        p.put("vnp_TmnCode", "TESTTMN1");
        p.put("vnp_Amount", String.valueOf(amountVnd * 100));
        p.put("vnp_BankCode", "NCB");
        p.put("vnp_OrderInfo", "Thanh toan ve don " + TxnRef.of(bookingId));
        p.put("vnp_PayDate", "20270101120000");
        p.put("vnp_ResponseCode", responseCode);
        p.put("vnp_TransactionStatus", responseCode);
        p.put("vnp_TransactionNo", txnNo);
        p.put("vnp_TxnRef", TxnRef.of(bookingId));
        p.put(VnpaySigner.SECURE_HASH, VnpaySigner.sign(p, SECRET));
        return p;
    }

    private ResultActions ipn(Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder req = get(IPN);
        params.forEach(req::param);
        return mvc.perform(req);
    }

    private String rspCode(Map<String, String> params) throws Exception {
        return JsonPath.read(ipn(params).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.RspCode");
    }

    private String bookingStatus(UUID id) {
        return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id);
    }

    private int available(String ticketTypeId) {
        return jdbc.queryForObject("SELECT available_quantity FROM ticket_types WHERE id = ?::uuid", Integer.class,
                ticketTypeId);
    }

    private int countPayments(UUID bookingId, String status) {
        return jdbc.queryForObject("SELECT count(*) FROM payments WHERE booking_id = ? AND status = ?", Integer.class,
                bookingId, status);
    }

    private static String txn() {
        return String.valueOf(System.nanoTime());
    }

    // ---------- Task 4.2 ----------

    @Test
    void paymentUrl_signedWithAmountTimes100_onlyOwner() throws Exception {
        String[] e = onSaleEvent(10);
        UUID bookingId = hold(customer, e, 2);

        String url = JsonPath.read(mvc.perform(post("/api/v1/bookings/{id}/payment-url", bookingId)
                        .header("Authorization", customer.bearer()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.paymentUrl");

        Map<String, String> q = new LinkedHashMap<>();
        for (String pair : URI.create(url).getRawQuery().split("&")) {
            String[] kv = pair.split("=", 2);
            q.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.US_ASCII));
        }
        assertThat(url).startsWith("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?");
        assertThat(q.get("vnp_Amount")).isEqualTo("100000000");               // 2 × 500.000 × 100
        assertThat(q.get("vnp_TxnRef")).isEqualTo(TxnRef.of(bookingId));
        assertThat(VnpaySigner.verify(q, SECRET)).isTrue();                    // chữ ký khớp đúng thuật toán

        mvc.perform(post("/api/v1/bookings/{id}/payment-url", bookingId).header("Authorization", auth.customer().bearer()))
                .andExpect(status().isNotFound());                             // người khác → 404
    }

    @Test
    void paymentUrl_expiredHold_409() throws Exception {
        UUID bookingId = hold(customer, onSaleEvent(10), 1);
        clock.advance(Duration.ofMinutes(11));

        mvc.perform(post("/api/v1/bookings/{id}/payment-url", bookingId).header("Authorization", customer.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_PAYABLE"));
    }

    // ---------- Task 4.3 ----------

    @Test
    void ipnSuccess_bookingPaid_repeat02() throws Exception {
        String[] e = onSaleEvent(10);
        UUID bookingId = hold(customer, e, 2);
        Map<String, String> params = ipnParams(bookingId, 1_000_000, txn(), "00");

        assertThat(rspCode(params)).isEqualTo("00");
        assertThat(bookingStatus(bookingId)).isEqualTo("PAID");
        assertThat(countPayments(bookingId, "SUCCEEDED")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT raw_payload ->> 'vnp_BankCode' FROM payments WHERE booking_id = ?",
                String.class, bookingId)).isEqualTo("NCB");                  // JSONB lưu nguyên văn

        assertThat(rspCode(params)).isEqualTo("02");                           // VNPay gọi lại → không làm gì
        assertThat(countPayments(bookingId, "SUCCEEDED")).isEqualTo(1);
        assertThat(available(e[1])).isEqualTo(8);
    }

    @Test
    void ipnBadSignature_97_wrongAmount_04_unknownOrder_01() throws Exception {
        UUID bookingId = hold(customer, onSaleEvent(10), 1);

        Map<String, String> tampered = ipnParams(bookingId, 500_000, txn(), "00");
        tampered.put("vnp_Amount", "100");                                     // sửa SAU khi ký → chữ ký sai
        assertThat(rspCode(tampered)).isEqualTo("97");

        assertThat(rspCode(ipnParams(bookingId, 1_000, txn(), "00"))).isEqualTo("04");   // ký đúng nhưng sai tiền
        assertThat(rspCode(ipnParams(UUID.randomUUID(), 500_000, txn(), "00"))).isEqualTo("01");

        assertThat(bookingStatus(bookingId)).isEqualTo("HELD");
        assertThat(countPayments(bookingId, "SUCCEEDED")).isZero();
    }

    @Test
    void ipnFailedPayment_staysHeld_canPayAgain() throws Exception {
        UUID bookingId = hold(customer, onSaleEvent(10), 1);

        assertThat(rspCode(ipnParams(bookingId, 500_000, "0", "24"))).isEqualTo("00");   // 24 = khách huỷ
        assertThat(bookingStatus(bookingId)).isEqualTo("HELD");
        assertThat(countPayments(bookingId, "FAILED")).isEqualTo(1);

        assertThat(rspCode(ipnParams(bookingId, 500_000, txn(), "00"))).isEqualTo("00");  // thử lại thành công
        assertThat(bookingStatus(bookingId)).isEqualTo("PAID");
    }

    @Test
    void fiveParallelIpns_onePayment_paidOnce() throws Exception {
        String[] e = onSaleEvent(10);
        UUID bookingId = hold(customer, e, 1);
        Map<String, String> params = ipnParams(bookingId, 500_000, txn(), "00");

        List<String> codes = runTogether(Collections.nCopies(5, () -> rspCode(params)));

        assertThat(codes).containsOnly("00", "02");
        assertThat(codes.stream().filter("00"::equals)).hasSize(1);
        assertThat(countPayments(bookingId, "SUCCEEDED")).isEqualTo(1);
        assertThat(bookingStatus(bookingId)).isEqualTo("PAID");
        assertThat(available(e[1])).isEqualTo(9);
    }

    @Test
    void latePayment_ticketsLeft_paidAndReReserved() throws Exception {
        String[] e = onSaleEvent(10);
        UUID bookingId = hold(customer, e, 2);
        expireAll();
        assertThat(bookingStatus(bookingId)).isEqualTo("EXPIRED");
        assertThat(available(e[1])).isEqualTo(10);

        assertThat(rspCode(ipnParams(bookingId, 1_000_000, txn(), "00"))).isEqualTo("00");

        assertThat(bookingStatus(bookingId)).isEqualTo("PAID");
        assertThat(available(e[1])).isEqualTo(8);                              // trừ lại vé
    }

    @Test
    void latePayment_soldOut_refunded() throws Exception {
        String[] e = onSaleEvent(2);
        UUID late = hold(customer, e, 2);
        expireAll();
        clock.setInstant(clock.instant().minus(Duration.ofMinutes(11)));       // quay lại trong giờ bán, người khác mua hết
        hold(auth.customer(), e, 2);

        assertThat(rspCode(ipnParams(late, 1_000_000, txn(), "00"))).isEqualTo("00");

        assertThat(bookingStatus(late)).isEqualTo("REFUNDED");
        assertThat(countPayments(late, "REFUNDED")).isEqualTo(1);
        assertThat(available(e[1])).isZero();                                  // không bán lố
    }

    @Test
    void ipnAndExpiryJobAtSameTime_ticketsStayConsistent() throws Exception {
        String[] e = onSaleEvent(10);
        UUID bookingId = hold(customer, e, 3);
        clock.advance(Duration.ofMinutes(11));                                 // đã quá hạn giữ chỗ
        Map<String, String> params = ipnParams(bookingId, 1_500_000, txn(), "00");

        runTogether(List.of(() -> rspCode(params), () -> {
            hooks.runExpiryJob();
            return "job";
        }));

        // Job thắng → EXPIRED rồi IPN giữ lại vé (PAID_LATE). IPN thắng → PAID, job bỏ qua.
        // Cả 2 đường: khách ĐÃ TRẢ TIỀN thì booking PAID và vé chỉ bị trừ đúng 1 lần.
        assertThat(bookingStatus(bookingId)).isEqualTo("PAID");
        assertThat(available(e[1])).isEqualTo(7);
    }

    // ---------- Task 4.4 ----------

    @Test
    void cancelEvent_paidRefunded_heldCancelledAndReleased() throws Exception {
        String[] e = onSaleEvent(10);
        UUID paid = hold(customer, e, 2);
        UUID held = hold(auth.customer(), e, 3);
        assertThat(rspCode(ipnParams(paid, 1_000_000, txn(), "00"))).isEqualTo("00");

        mvc.perform(post("/api/v1/organizer/events/{id}/cancel", e[0]).header("Authorization", organizer.bearer()))
                .andExpect(status().isOk());

        assertThat(bookingStatus(paid)).isEqualTo("REFUNDED");
        assertThat(countPayments(paid, "REFUNDED")).isEqualTo(1);
        assertThat(bookingStatus(held)).isEqualTo("CANCELLED");
        assertThat(available(e[1])).isEqualTo(8);                              // vé HELD được nhả, vé PAID thì không
    }

    // ---------- tiện ích ----------

    private void expireAll() {
        clock.advance(Duration.ofMinutes(11));
        hooks.runExpiryJob();
    }

    /** Chạy các task CÙNG LÚC (CountDownLatch giữ ở vạch xuất phát). f.get() ném lại lỗi nếu có. */
    private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        try {
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<T> out = new ArrayList<>();
            for (Future<T> f : futures) out.add(f.get(60, TimeUnit.SECONDS));
            return out;
        } finally {
            pool.shutdownNow();
        }
    }
}