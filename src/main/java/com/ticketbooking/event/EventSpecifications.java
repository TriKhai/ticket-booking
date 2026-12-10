package com.ticketbooking.event;

import com.ticketbooking.common.util.LikePatterns;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

/**
 * Phiên bản (b): mỗi tiêu chí là một Specification, ghép bằng AND.
 * Hibernate dịch sang SQL và luôn dùng tham số bind, nên không thể bị SQL injection qua giá trị lọc.
 */
final class EventSpecifications {

    private EventSpecifications() {
    }

    static Specification<Event> matching(EventSearchCriteria c) {
        List<Specification<Event>> specs = new ArrayList<>();
        specs.add(published());
        if (c.q() != null) specs.add(titleContains(c.q()));
        if (c.city() != null) specs.add(inCity(c.city()));
        if (c.venueId() != null) specs.add((root, query, cb) -> cb.equal(root.get("venue").get("id"), c.venueId()));
        if (c.organizerId() != null) specs.add((root, query, cb) -> cb.equal(root.get("organizerId"), c.organizerId()));
        if (c.from() != null) specs.add((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("startsAt"), c.from()));
        if (c.to() != null) specs.add((root, query, cb) -> cb.lessThan(root.get("startsAt"), c.to()));
        if (!c.categoryCodes().isEmpty()) specs.add(hasAnyCategory(c.categoryCodes()));
        if (c.hasTicketTypeFilter()) specs.add(hasMatchingTicketType(c));
        return Specification.allOf(specs);
    }

    static Specification<Event> published() {
        return (root, query, cb) -> cb.equal(root.get("status"), EventStatus.PUBLISHED);
    }

    /** title ILIKE '%q%': dùng ilike của Hibernate để index trigram trên cột title dùng được. */
    static Specification<Event> titleContains(String q) {
        return (root, query, cb) -> ((HibernateCriteriaBuilder) cb)
                .ilike(root.get("title"), LikePatterns.contains(q), LikePatterns.ESCAPE);
    }

    static Specification<Event> inCity(String city) {
        return (root, query, cb) -> cb.equal(cb.lower(root.get("venue").get("city")), city.toLowerCase(Locale.ROOT));
    }

    /** EXISTS (select 1 from event_categories ... where code in (...)): không nhân bản dòng event. */
    static Specification<Event> hasAnyCategory(List<String> codes) {
        return (root, query, cb) -> {
            Subquery<Short> sub = query.subquery(Short.class);
            Root<Event> sameEvent = sub.correlate(root);
            Join<Event, Category> category = sameEvent.join("categories");
            sub.select(category.get("id")).where(category.get("code").in(codes));
            return cb.exists(sub);
        };
    }

    /** Có ít nhất 1 hạng vé thoả CÙNG LÚC khoảng giá và còn vé. */
    static Specification<Event> hasMatchingTicketType(EventSearchCriteria c) {
        return (root, query, cb) -> {
            Subquery<java.util.UUID> sub = query.subquery(java.util.UUID.class);
            Root<TicketType> tt = sub.from(TicketType.class);
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.equal(tt.get("eventId"), root.get("id")));
            if (c.priceFrom() != null) conditions.add(cb.greaterThanOrEqualTo(tt.get("price"), c.priceFrom()));
            if (c.priceTo() != null) conditions.add(cb.lessThanOrEqualTo(tt.get("price"), c.priceTo()));
            if (c.onlyAvailable()) conditions.add(cb.greaterThan(tt.get("availableQuantity"), 0));
            sub.select(tt.get("id")).where(conditions.toArray(Predicate[]::new));
            return cb.exists(sub);
        };
    }
}