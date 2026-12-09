package com.ticketbooking.booking;

import static com.ticketbooking.booking.BookingFixture.json;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.booking.BookingFixture.SaleEvent;
import com.ticketbooking.support.MutableClock;
import com.ticketbooking.support.MutableClockConfig;
import com.ticketbooking.support.TestAuth;
import com.ticketbooking.support.TestAuth.TestUser;
import java.time.Duration;
import java.util.UUID;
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
import org.testcontainers.junit.jupiter.Testcontainers;

/** Task 3.3 + 3.4 qua API thật: giữ chỗ, Idempotency-Key, xem/huỷ, hết hạn, các lỗi nghiệp vụ. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class, MutableClockConfig.class})
class BookingIntegrationTest {

    private static final String BASE = "/api/v1/bookings";
    private static final String TYPES = """
            [{"name":"VIP","price":1500000,"totalQuantity":10,"maxPerOrder":4},
             {"name":"Thường","price":500000,"totalQuantity":1,"maxPerOrder":4}]""";

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired HoldExpiryJob job;      // run() lặp tới khi hết lô: DB dùng chung, có thể còn booking hết hạn của test khác

    private BookingFixture fx;
    private TestUser organizer;
    private TestUser customer;
    private String venueId;

    @BeforeEach
    void setUp() throws Exception {
        fx = new BookingFixture(mvc, clock, jdbc);
        fx.resetClock();
        organizer = auth.organizer();
        customer = auth.customer();
        venueId = fx.venue(auth.admin());
    }

    private ResultActions hold(TestUser user, String key, String body) throws Exception {
        return mvc.perform(post(BASE).header("Authorization", user.bearer()).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private UUID holdOk(TestUser user, String body) throws Exception {
        String res = hold(user, UUID.randomUUID().toString(), body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(res, "$.id"));
    }

    @Test
    void hold_createsHeldBooking_priceFromDb_andReservesTickets() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);

        hold(customer, "k-" + UUID.randomUUID(), json(e.id(), e.type("VIP"), 2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("HELD"))
                .andExpect(jsonPath("$.totalAmount").value(3000000))
                .andExpect(jsonPath("$.items[0].unitPrice").value(1500000))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.holdExpiresAt").value(clock.instant().plus(Duration.ofMinutes(10)).toString()));

        assertThat(fx.available(e.type("VIP"))).isEqualTo(8);
    }

    @Test
    void sameKeySameBody_returns200SameBooking_ticketsReservedOnce() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);
        String key = "k-" + UUID.randomUUID();
        String body = json(e.id(), e.type("VIP"), 1);

        String first = hold(customer, key, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        hold(customer, key, body).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((String) JsonPath.read(first, "$.id")));

        assertThat(fx.available(e.type("VIP"))).isEqualTo(9);
        assertThat(fx.countBookings(e.id(), "HELD")).isEqualTo(1);
    }

    @Test
    void sameKeyDifferentBody_422() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);
        String key = "k-" + UUID.randomUUID();

        hold(customer, key, json(e.id(), e.type("VIP"), 1)).andExpect(status().isCreated());
        hold(customer, key, json(e.id(), e.type("VIP"), 2))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

        assertThat(fx.available(e.type("VIP"))).isEqualTo(9);
    }

    @Test
    void twoTypes_secondSoldOut_wholeOrderRolledBack() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);
        holdOk(auth.customer(), json(e.id(), e.type("Thường"), 1));     // người khác mua hết hạng "Thường"

        hold(customer, "k-" + UUID.randomUUID(), json(e.id(), e.type("VIP"), 1, e.type("Thường"), 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SOLD_OUT"));

        assertThat(fx.available(e.type("VIP"))).isEqualTo(10);          // VIP đã trừ rồi được hoàn (rollback)
        assertThat(fx.available(e.type("Thường"))).isZero();
    }

    @Test
    void expiredHold_jobReleasesTickets() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);
        UUID bookingId = holdOk(customer, json(e.id(), e.type("VIP"), 3));
        assertThat(fx.available(e.type("VIP"))).isEqualTo(7);

        clock.advance(Duration.ofMinutes(11));
        job.run();

        assertThat(fx.status(bookingId)).isEqualTo("EXPIRED");
        assertThat(fx.available(e.type("VIP"))).isEqualTo(10);
    }

    @Test
    void notExpiredYet_jobLeavesBookingAlone() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);
        UUID bookingId = holdOk(customer, json(e.id(), e.type("VIP"), 1));

        clock.advance(Duration.ofMinutes(9));
        job.run();

        assertThat(fx.status(bookingId)).isEqualTo("HELD");
        assertThat(fx.available(e.type("VIP"))).isEqualTo(9);
    }

    @Test
    void cancel_releasesTickets_secondCancel409() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);
        UUID bookingId = holdOk(customer, json(e.id(), e.type("VIP"), 2));

        mvc.perform(post(BASE + "/{id}/cancel", bookingId).header("Authorization", customer.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(fx.available(e.type("VIP"))).isEqualTo(10);

        mvc.perform(post(BASE + "/{id}/cancel", bookingId).header("Authorization", customer.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_CANCELLABLE"));
        assertThat(fx.available(e.type("VIP"))).isEqualTo(10);           // không nhả lần 2
    }

    @Test
    void expiredThenCancel_409_noDoubleRelease() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);
        UUID bookingId = holdOk(customer, json(e.id(), e.type("VIP"), 2));
        clock.advance(Duration.ofMinutes(11));
        job.run();

        mvc.perform(post(BASE + "/{id}/cancel", bookingId).header("Authorization", customer.bearer()))
                .andExpect(status().isConflict());
        assertThat(fx.available(e.type("VIP"))).isEqualTo(10);
    }

    @Test
    void getAndList_ownBookingsOnly_otherUser404() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);
        UUID bookingId = holdOk(customer, json(e.id(), e.type("VIP"), 1));
        TestUser other = auth.customer();

        mvc.perform(get(BASE + "/{id}", bookingId).header("Authorization", customer.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));
        mvc.perform(get(BASE + "/me").header("Authorization", customer.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(bookingId.toString()))
                .andExpect(jsonPath("$.totalElements").value(1));

        mvc.perform(get(BASE + "/{id}", bookingId).header("Authorization", other.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(post(BASE + "/{id}/cancel", bookingId).header("Authorization", other.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get(BASE + "/me").header("Authorization", other.bearer()))
                .andExpect(jsonPath("$.totalElements").value(0));
        assertThat(fx.status(bookingId)).isEqualTo("HELD");
    }

    @Test
    void beforeSaleStarts_orDraft_409NotOnSale() throws Exception {
        SaleEvent notYet = fx.published(organizer, venueId, TYPES);      // chưa tua đồng hồ → chưa tới giờ bán
        hold(customer, "k-" + UUID.randomUUID(), json(notYet.id(), notYet.type("VIP"), 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_ON_SALE"));

        SaleEvent draft = fx.draft(organizer, venueId, TYPES);
        clock.advance(Duration.ofDays(2));
        hold(customer, "k-" + UUID.randomUUID(), json(draft.id(), draft.type("VIP"), 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_ON_SALE"));

        assertThat(fx.available(notYet.type("VIP"))).isEqualTo(10);
    }

    @Test
    void quantityLimits_perOrder_andPerUser_400() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);

        hold(customer, "k-" + UUID.randomUUID(), json(e.id(), e.type("VIP"), 5))   // maxPerOrder = 4
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("QUANTITY_EXCEEDS_LIMIT"));

        holdOk(customer, json(e.id(), e.type("VIP"), 4));
        holdOk(customer, json(e.id(), e.type("VIP"), 4));                          // đủ 8 = max-tickets-per-user
        hold(customer, "k-" + UUID.randomUUID(), json(e.id(), e.type("VIP"), 1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("QUANTITY_EXCEEDS_LIMIT"));

        assertThat(fx.available(e.type("VIP"))).isEqualTo(2);
    }

    @Test
    void badRequests_400() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);

        mvc.perform(post(BASE).header("Authorization", customer.bearer())          // thiếu Idempotency-Key
                        .contentType(MediaType.APPLICATION_JSON).content(json(e.id(), e.type("VIP"), 1)))
                .andExpect(status().isBadRequest());
        hold(customer, "x".repeat(65), json(e.id(), e.type("VIP"), 1))             // key quá 64 ký tự
                .andExpect(status().isBadRequest());
        hold(customer, "k-" + UUID.randomUUID(), json(e.id(), e.type("VIP"), 1, e.type("VIP"), 1))  // trùng hạng vé
                .andExpect(status().isBadRequest());
        hold(customer, "k-" + UUID.randomUUID(), json(e.id(), e.type("VIP"), 0))   // quantity < 1
                .andExpect(status().isBadRequest());

        assertThat(fx.available(e.type("VIP"))).isEqualTo(10);
    }

    @Test
    void ticketTypeOfAnotherEvent_rejected() throws Exception {
        SaleEvent e = fx.onSale(organizer, venueId, TYPES);
        fx.resetClock();
        SaleEvent other = fx.onSale(organizer, venueId, TYPES);

        hold(customer, "k-" + UUID.randomUUID(), json(e.id(), other.type("VIP"), 1))
                .andExpect(status().is4xxClientError());
        assertThat(fx.available(other.type("VIP"))).isEqualTo(10);
    }

    @Test
    void unauthenticated_401() throws Exception {
        mvc.perform(get(BASE + "/me")).andExpect(status().isUnauthorized());
    }
}
