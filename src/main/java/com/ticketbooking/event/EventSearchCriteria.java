package com.ticketbooking.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Tiêu chí tìm kiếm sự kiện. Bất biến (mọi field final, không setter), tạo bằng Builder.
 * Field null = không lọc theo tiêu chí đó.
 */
final class EventSearchCriteria {
    
    private final String q;
    private final String city;
    private final UUID venueId;
    private final List<String> categoryCodes;
    private final Instant from;
    private final Instant to;
    private final BigDecimal priceFrom;
    private final BigDecimal priceTo;
    private final boolean onlyAvailable;
    private final UUID organizerId;

    private EventSearchCriteria(Builder b) {
        this.q = b.q;
        this.city = b.city;
        this.venueId = b.venueId;
        this.categoryCodes = b.categoryCodes == null ? List.of() : List.copyOf(b.categoryCodes);
        this.from = b.from;
        this.to = b.to;
        this.priceFrom = b.priceFrom;
        this.priceTo = b.priceTo;
        this.onlyAvailable = b.onlyAvailable;
        this.organizerId = b.organizerId;
    }

    static Builder builder() {
        return new Builder();
    }

    String q() { return q; }
    String city() { return city; }
    UUID venueId() { return venueId; }
    List<String> categoryCodes() { return categoryCodes; }
    Instant from() { return from; }
    Instant to() { return to; }
    BigDecimal priceFrom() { return priceFrom; }
    BigDecimal priceTo() { return priceTo; }
    boolean onlyAvailable() { return onlyAvailable; }
    UUID organizerId() { return organizerId; }

    /** Có điều kiện nào trên hạng vé không (khoảng giá, còn vé) → cần EXISTS vào ticket_types. */
    boolean hasTicketTypeFilter() {
        return priceFrom != null || priceTo != null || onlyAvailable;
    }

    static final class Builder {
        private String q;
        private String city;
        private UUID venueId;
        private List<String> categoryCodes;
        private Instant from;
        private Instant to;
        private BigDecimal priceFrom;
        private BigDecimal priceTo;
        private boolean onlyAvailable;
        private UUID organizerId;

        private Builder() {
        }

        Builder q(String q) { this.q = q; return this; }
        Builder city(String city) { this.city = city; return this; }
        Builder venueId(UUID venueId) { this.venueId = venueId; return this; }
        Builder categoryCodes(List<String> codes) { this.categoryCodes = codes; return this; }
        Builder from(Instant from) { this.from = from; return this; }
        Builder to(Instant to) { this.to = to; return this; }
        Builder priceFrom(BigDecimal priceFrom) { this.priceFrom = priceFrom; return this; }
        Builder priceTo(BigDecimal priceTo) { this.priceTo = priceTo; return this; }
        Builder onlyAvailable(boolean onlyAvailable) { this.onlyAvailable = onlyAvailable; return this; }
        Builder organizerId(UUID organizerId) { this.organizerId = organizerId; return this; }

        EventSearchCriteria build() {
            return new EventSearchCriteria(this);
        }
    }

    














}
