package com.ticketbooking.event;

import com.ticketbooking.event.dto.CategoryResponse;
import com.ticketbooking.event.dto.EventResponse;
import com.ticketbooking.event.dto.EventSummary;
import com.ticketbooking.event.dto.OrganizerEventSummary;
import com.ticketbooking.event.dto.PublicEventDetail;
import com.ticketbooking.event.dto.TicketTypeResponse;
import com.ticketbooking.event.dto.VenueResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;


/**
 * KHÔNG CÒN DÙNG: đã thay bằng EventMapper (MapStruct, task 2.4).
 * Giữ lại để so sánh map bằng tay với code MapStruct sinh ra
 * (target/generated-sources/annotations/.../EventMapperImpl.java).
 */
/** Chuyển entity → DTO bằng tay. Task 2.4 sẽ thay bằng MapStruct. */
final class EventDtos {

    private EventDtos() {
    }

    static VenueResponse venue(Venue v) {
        return new VenueResponse(v.getId(), v.getName(), v.getAddress(), v.getCity(), v.getCapacity(), v.isActive());
    }

    static CategoryResponse category(Category c) {
        return new CategoryResponse(c.getId(), c.getCode(), c.getName(), c.isActive());
    }

    static TicketTypeResponse ticketType(TicketType t) {
        return new TicketTypeResponse(t.getId(), t.getName(), t.getPrice(), t.getTotalQuantity(),
                t.getAvailableQuantity(), t.getMaxPerOrder());
    }

    static OrganizerEventSummary summary(Event e) {
        return new OrganizerEventSummary(e.getId(), e.getTitle(), e.getVenue().getName(), e.getStartsAt(), e.getStatus());
    }

    static EventResponse detail(Event e, List<TicketType> ticketTypes) {
        List<String> categories = e.getCategories().stream()
                .sorted(Comparator.comparing(Category::getId))
                .map(Category::getCode)
                .toList();
        return new EventResponse(e.getId(), e.getTitle(), e.getDescription(), venue(e.getVenue()), categories,
                e.getStartsAt(), e.getSaleStartsAt(), e.getSaleEndsAt(), e.getStatus(), e.getVersion(),
                ticketTypes.stream().map(EventDtos::ticketType).toList());
    }


    static EventSummary publicSummary(Event e, List<TicketType> types, Instant now) {
        BigDecimal minPrice = types.stream().map(TicketType::getPrice).min(Comparator.naturalOrder()).orElse(null);
        return new EventSummary(e.getId(), e.getTitle(), e.getVenue().getName(), e.getVenue().getCity(),
                e.getStartsAt(), minPrice, e.isOnSale(now));
    }

    static PublicEventDetail publicDetail(Event e, List<TicketType> types, Instant now) {
        return new PublicEventDetail(e.getId(), e.getTitle(), e.getDescription(), venue(e.getVenue()),
                categoryCodes(e), e.getStartsAt(), e.getSaleStartsAt(), e.getSaleEndsAt(), e.isOnSale(now),
                types.stream().map(EventDtos::ticketType).toList());
    }

    private static List<String> categoryCodes(Event e) {
        return e.getCategories().stream().sorted(Comparator.comparing(Category::getId)).map(Category::getCode).toList();
    }
}