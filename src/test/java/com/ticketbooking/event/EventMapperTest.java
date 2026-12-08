package com.ticketbooking.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.ticketbooking.event.dto.EventSummary;
import com.ticketbooking.event.dto.OrganizerEventSummary;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Mapper là class thường do MapStruct sinh ra: test được mà không cần Spring hay DB. */
class EventMapperTest {

    private final EventMapper mapper = new EventMapperImpl();
    private final Instant now = Instant.parse("2026-12-01T10:00:00Z");
    private final Venue venue = new Venue("Nhà hát Lớn", "1 Tràng Tiền", "Hà Nội", 600);
    private final Event event = Event.draft(UUID.randomUUID(), "  Đêm nhạc  ", "mô tả", venue, Set.of(),
            now.plus(Duration.ofDays(30)), now.plus(Duration.ofDays(1)), now.plus(Duration.ofDays(29)), now);

    @Test
    void organizerSummary_takesVenueName() {
        OrganizerEventSummary s = mapper.toOrganizerSummary(event);
        assertThat(s.title()).isEqualTo("Đêm nhạc");
        assertThat(s.venueName()).isEqualTo("Nhà hát Lớn");
        assertThat(s.status()).isEqualTo(EventStatus.DRAFT);
    }

    @Test
    void publicSummary_computesMinPrice_andOnSale() {
        List<TicketType> types = List.of(
                new TicketType(event.getId(), "VIP", new BigDecimal("2000000"), 10, 2),
                new TicketType(event.getId(), "Thường", new BigDecimal("500000"), 100, 4));

        EventSummary s = mapper.toPublicSummary(event, types, now);

        assertThat(s.minPrice()).isEqualByComparingTo("500000");
        assertThat(s.city()).isEqualTo("Hà Nội");
        assertThat(s.onSale()).isFalse();                   // DRAFT thì không bao giờ đang bán
        assertThat(mapper.toPublicSummary(event, List.of(), now).minPrice()).isNull();
    }
}