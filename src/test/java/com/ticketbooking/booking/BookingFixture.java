package com.ticketbooking.booking;

import com.jayway.jsonpath.JsonPath;
import com.ticketbooking.support.MutableClock;
import com.ticketbooking.support.TestAuth.TestUser;
import com.ticketbooking.support.TestEvents;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Dựng dữ liệu cho test Mốc 3: event đã PUBLISH và đang trong giờ bán.
 *
 * <p>Publish yêu cầu saleStartsAt ở TƯƠNG LAI (TestEvents đặt +1 ngày), nên: tạo + publish xong mới
 * tua đồng hồ qua giờ mở bán. MutableClock dùng chung cả context → test luôn gọi {@link #resetClock()}
 * ở @BeforeEach để không phụ thuộc test chạy trước đã tua tới đâu.
 */
class BookingFixture {

    private final MockMvc mvc;
    private final MutableClock clock;
    private final JdbcTemplate jdbc;
    private final TestEvents events;

    BookingFixture(MockMvc mvc, MutableClock clock, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.clock = clock;
        this.jdbc = jdbc;
        this.events = new TestEvents(mvc);
    }

    /** Event vừa tạo: id + map tên hạng vé → id hạng vé. */
    record SaleEvent(UUID id, Map<String, UUID> ticketTypes) {
        UUID type(String name) {
            return ticketTypes.get(name);
        }
    }

    void resetClock() {
        clock.setInstant(java.time.Instant.now());
    }

    /** Tạo + publish, CHƯA tua đồng hồ (dùng cho test "chưa mở bán"). */
    SaleEvent published(TestUser organizer, String venueId, String ticketTypesJson) throws Exception {
        SaleEvent e = draft(organizer, venueId, ticketTypesJson);
        events.publish(organizer.bearer(), e.id().toString());
        return e;
    }

    /** Tạo + publish + tua đồng hồ 2 ngày → đang trong giờ bán (mở +1 ngày, đóng +29 ngày). */
    SaleEvent onSale(TestUser organizer, String venueId, String ticketTypesJson) throws Exception {
        SaleEvent e = published(organizer, venueId, ticketTypesJson);
        clock.advance(Duration.ofDays(2));
        return e;
    }

    SaleEvent draft(TestUser organizer, String venueId, String ticketTypesJson) throws Exception {
        String body = events.create(organizer.bearer(),
                TestEvents.eventJson("Booking " + UUID.randomUUID(), venueId, "[1]", ticketTypesJson));
        List<Map<String, Object>> types = JsonPath.read(body, "$.ticketTypes");
        Map<String, UUID> byName = new LinkedHashMap<>();
        for (Map<String, Object> t : types) {
            byName.put((String) t.get("name"), UUID.fromString((String) t.get("id")));
        }
        return new SaleEvent(UUID.fromString(JsonPath.read(body, "$.id")), byName);
    }

    String venue(TestUser admin) throws Exception {
        return events.venue(admin.bearer(), "Nhà hát " + UUID.randomUUID());
    }

    int available(UUID ticketTypeId) {
        return jdbc.queryForObject("SELECT available_quantity FROM ticket_types WHERE id = ?", Integer.class,
                ticketTypeId);
    }

    String status(UUID bookingId) {
        return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
    }

    int countBookings(UUID eventId, String status) {
        return jdbc.queryForObject("SELECT count(*) FROM bookings WHERE event_id = ? AND status = ?",
                Integer.class, eventId, status);
    }

    /** User CUSTOMER chèn thẳng DB: không qua API đăng ký (bcrypt chậm) – dùng khi gọi facade trực tiếp. */
    UUID insertCustomer() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users (id, email, password_hash, full_name, role, enabled, created_at, updated_at)
                VALUES (?, ?, 'x', 'Load', 'CUSTOMER', true, now(), now())""", id, id + "@load.test");
        return id;
    }

    static HoldRequest request(UUID eventId, UUID ticketTypeId, int quantity) {
        return new HoldRequest(eventId, List.of(new HoldRequest.Item(ticketTypeId, quantity)));
    }

    static String json(UUID eventId, Object... typeAndQty) {
        StringBuilder items = new StringBuilder();
        for (int i = 0; i < typeAndQty.length; i += 2) {
            if (i > 0) items.append(',');
            items.append("{\"ticketTypeId\":\"%s\",\"quantity\":%s}".formatted(typeAndQty[i], typeAndQty[i + 1]));
        }
        return "{\"eventId\":\"%s\",\"items\":[%s]}".formatted(eventId, items);
    }

    MockMvc mvc() {
        return mvc;
    }
}
