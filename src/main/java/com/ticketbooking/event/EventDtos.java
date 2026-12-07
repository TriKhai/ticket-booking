package com.ticketbooking.event;

import com.ticketbooking.event.dto.CategoryResponse;
import com.ticketbooking.event.dto.EventResponse;
import com.ticketbooking.event.dto.OrganizerEventSummary;
import com.ticketbooking.event.dto.TicketTypeResponse;
import com.ticketbooking.event.dto.VenueResponse;
import java.util.Comparator;
import java.util.List;

/** Chuyển entity → DTO bằng tay. Task 2.4 sẽ thay bằng MapStruct. */
final class EventDtos {

    private EventDtos() {
    }

    static VenueResponse venue(Venue v) {
        return new VenueResponse(v.getId(), v.getName(), v.getAddress(), v.getCity(), v.getCapacity());
    }

    static CategoryResponse category(Category c) {
        return new CategoryResponse(c.getId(), c.getCode(), c.getName());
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
}