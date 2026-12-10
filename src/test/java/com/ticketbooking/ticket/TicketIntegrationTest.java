package com.ticketbooking.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.booking.BookingPayments;
import com.ticketbooking.common.outbox.OutboxTestHooks;
import com.ticketbooking.support.MutableClock;
import com.ticketbooking.support.MutableClockConfig;
import com.ticketbooking.support.TestAuth;
import com.ticketbooking.support.TestAuth.TestUser;
import com.ticketbooking.support.TestEvents;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Mốc 5: phát hành vé khi PAID, xem vé + QR, soát vé (kể cả 2 cổng cùng lúc), huỷ vé khi hoàn tiền, email. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "management.health.mail.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class, MutableClockConfig.class, OutboxTestHooks.class})
class TicketIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired BookingPayments bookingPayments;
    @Autowired OutboxTestHooks outbox;
    @Autowired TicketCodec codec;

    /** Không có SMTP trong test → mock, bắt email đã "gửi". */
    @MockitoBean JavaMailSender mail;

    private TestEvents events;
    private TestUser organizer;
    private TestUser customer;
    private String eventId;
    private String ticketTypeId;

    @BeforeEach
    void setUp() throws Exception {
        clearInvocations(mail);
        when(mail.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        clock.setInstant(Instant.now());
        events = new TestEvents(mvc);
        organizer = auth.organizer();
        customer = auth.customer();
        String venue = events.venue(auth.admin().bearer(), "Sân " + UUID.randomUUID());
        String body = events.create(organizer.bearer(), TestEvents.eventJson("Đêm nhạc " + UUID.randomUUID(), venue,
                "[1]", """
                        [{"name":"VIP","price":1000000,"totalQuantity":50,"maxPerOrder":4}]"""));
        eventId = JsonPath.read(body, "$.id");
        ticketTypeId = JsonPath.read(body, "$.ticketTypes[0].id");
        events.publish(organizer.bearer(), eventId);
        clock.advance(Duration.ofDays(2));
    }

    /** Đặt + "thanh toán" (gọi thẳng BookingPayments.markPaid như IPN làm). Trả bookingId. */
    private UUID paidBooking(TestUser user, int qty) throws Exception {
        String res = mvc.perform(post("/api/v1/bookings").header("Authorization", user.bearer())
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":"%s","items":[{"ticketTypeId":"%s","quantity":%d}]}
                                """.formatted(eventId, ticketTypeId, qty)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID bookingId = UUID.fromString(JsonPath.read(res, "$.id"));
        tx.executeWithoutResult(s -> bookingPayments.markPaid(bookingId));
        return bookingId;
    }

    private List<String> codes(UUID bookingId) {
        return jdbc.queryForList("SELECT code FROM tickets WHERE booking_id = ? ORDER BY id", String.class, bookingId);
    }

    private ResultActions scan(TestUser scanner, String event, String code) throws Exception {
        return mvc.perform(post("/api/v1/checkin").header("Authorization", scanner.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"eventId":"%s","code":"%s"}""".formatted(event, code)));
    }

    // ---------- Task 5.1 ----------

    @Test
    void paid_issuesOneTicketPerSeat_signedCodes_outboxRow() throws Exception {
        UUID bookingId = paidBooking(customer, 3);

        List<String> codes = codes(bookingId);
        assertThat(codes).hasSize(3).doesNotHaveDuplicates();
        codes.forEach(c -> assertThat(codec.decode(c)).isPresent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'TICKETS_ISSUED'",
                Integer.class, bookingId)).isEqualTo(1);
    }

    @Test
    void myTickets_andQrPng_onlyOwner() throws Exception {
        UUID bookingId = paidBooking(customer, 2);
        String ticketId = jdbc.queryForObject("SELECT id::text FROM tickets WHERE booking_id = ? LIMIT 1", String.class,
                bookingId);

        mvc.perform(get("/api/v1/tickets/me").header("Authorization", customer.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].ticketTypeName").value("VIP"))
                .andExpect(jsonPath("$.content[0].status").value("ISSUED"));

        byte[] png = mvc.perform(get("/api/v1/tickets/{id}/qr", ticketId).header("Authorization", customer.bearer()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(png).startsWith(0x89, 'P', 'N', 'G');                           // chữ ký file PNG

        mvc.perform(get("/api/v1/tickets/{id}/qr", ticketId).header("Authorization", auth.customer().bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void ticketsEmail_sentWithInlineQr() throws Exception {
        UUID bookingId = paidBooking(customer, 2);

        outbox.publishPending();

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail, atLeastOnce()).send(sent.capture());
        assertThat(sent.getAllValues()).anySatisfy(m -> {
            assertThat(m.getAllRecipients()[0].toString()).isEqualTo(customer.email());
            assertThat(m.getSubject()).startsWith("Vé của bạn");
        });
        assertThat(jdbc.queryForObject("SELECT published_at IS NOT NULL FROM outbox_events WHERE aggregate_id = ?",
                Boolean.class, bookingId)).isTrue();
    }

    // ---------- Task 5.2 ----------

    @Test
    void checkin_organizerAndAssignedStaff_once() throws Exception {
        List<String> codes = codes(paidBooking(customer, 2));
        TestUser staff = auth.staff();
        mvc.perform(put("/api/v1/organizer/events/{id}/staff", eventId).header("Authorization", organizer.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"%s\"]}".formatted(staff.id())))
                .andExpect(status().isOk());

        scan(organizer, eventId, codes.get(0)).andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketTypeName").value("VIP"));
        scan(staff, eventId, codes.get(1)).andExpect(status().isOk());

        scan(staff, eventId, codes.get(0)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_CHECKED_IN"));
    }

    @Test
    void checkin_rejectsForgedCode_wrongEvent_andStrangers() throws Exception {
        String code = codes(paidBooking(customer, 1)).getFirst();
        int i = code.indexOf('.') + 5;                                              // 1 ký tự giữa phần chữ ký
        String forged = code.substring(0, i) + (code.charAt(i) == 'A' ? 'B' : 'A') + code.substring(i + 1);
        String sameBytesOtherSpelling = code.substring(0, code.length() - 1)        // ký tự cuối có bit thừa
                + (code.charAt(code.length() - 1) == 'A' ? 'B' : 'A');

        scan(organizer, eventId, forged).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TICKET"));
        scan(organizer, eventId, sameBytesOtherSpelling).andExpect(status().isBadRequest());
        scan(auth.staff(), eventId, code).andExpect(status().isForbidden());       // STAFF chưa được phân công
        scan(customer, eventId, code).andExpect(status().isForbidden());           // CUSTOMER

        TestUser otherOrganizer = auth.organizer();
        String otherEvent = JsonPath.read(events.create(otherOrganizer.bearer(), TestEvents.eventJson("Khác", 
                events.venue(auth.admin().bearer(), "Sân " + UUID.randomUUID()), "[1]", TestEvents.ONE_TYPE)), "$.id");
        scan(otherOrganizer, otherEvent, code).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TICKET_WRONG_EVENT"));

        assertThat(jdbc.queryForObject("SELECT status FROM tickets WHERE code = ?", String.class, code)).isEqualTo("ISSUED");
    }

    @Test
    void twoGatesScanSameTicket_exactlyOneSucceeds() throws Exception {
        String code = codes(paidBooking(customer, 1)).getFirst();
        TestUser staff = auth.staff();
        mvc.perform(put("/api/v1/organizer/events/{id}/staff", eventId).header("Authorization", organizer.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"userIds\":[\"%s\"]}".formatted(staff.id())));

        List<Callable<Integer>> gates = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            TestUser scanner = i % 2 == 0 ? organizer : staff;
            gates.add(() -> scan(scanner, eventId, code).andReturn().getResponse().getStatus());
        }
        List<Integer> statuses = runTogether(gates);

        assertThat(statuses.stream().filter(s -> s == 200)).hasSize(1);
        assertThat(statuses.stream().filter(s -> s == 409)).hasSize(5);
    }

    @Test
    void eventCancelled_ticketsVoided_refundEmail() throws Exception {
        UUID bookingId = paidBooking(customer, 1);
        String code = codes(bookingId).getFirst();

        mvc.perform(post("/api/v1/organizer/events/{id}/cancel", eventId).header("Authorization", organizer.bearer()))
                .andExpect(status().isOk());

        scan(organizer, eventId, code).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TICKET_VOIDED"));

        outbox.publishPending();
        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, atLeastOnce()).send(sent.capture());
        assertThat(sent.getAllValues()).anySatisfy(m -> {
            assertThat(m.getTo()).containsExactly(customer.email());
            assertThat(m.getText()).contains("sự kiện đã bị huỷ");
        });
    }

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
