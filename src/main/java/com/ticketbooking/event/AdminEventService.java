package com.ticketbooking.event;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.common.web.PageResponse;
import com.ticketbooking.event.dto.AdminEventDetail;
import com.ticketbooking.event.dto.AdminEventSummary;
import com.ticketbooking.event.dto.OrganizerInfo;
import com.ticketbooking.user.User;
import com.ticketbooking.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin xem/huỷ MỌI sự kiện (mọi trạng thái, mọi organizer) – không có bước kiểm tra chủ sở hữu. */
@Service
class AdminEventService {
    private final EventRepository events;
    private final TicketTypeRepository ticketTypes;
    private final UserRepository users;
    private final EventMapper mapper;
    private final Clock clock;
    private final ApplicationEventPublisher publisher;

    AdminEventService(
        EventRepository events, 
        TicketTypeRepository ticketTypes, 
        UserRepository users,
        EventMapper mapper, Clock clock,
        ApplicationEventPublisher publisher
    ) {
        this.events = events;
        this.ticketTypes = ticketTypes;
        this.users = users;
        this.mapper = mapper;
        this.clock = clock;
        this.publisher = publisher;
    }

    /** Khoảng [from, to) áp vào giờ diễn ra (startsAt). Tham số null/rỗng = không lọc. */
    @Transactional(readOnly = true)
    PageResponse<AdminEventSummary> search(String q, EventStatus status, UUID organizerId, Instant from, Instant to,
                                           Pageable pageable) {
        List<Specification<Event>> specs = new ArrayList<>();
        if (q != null && !q.isBlank()) specs.add(EventSpecifications.titleContains(q.trim()));
        if (status != null) specs.add((root, query, cb) -> cb.equal(root.get("status"), status));
        if (organizerId != null) specs.add((root, query, cb) -> cb.equal(root.get("organizerId"), organizerId));
        if (from != null) specs.add((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("startsAt"), from));
        if (to != null) specs.add((root, query, cb) -> cb.lessThan(root.get("startsAt"), to));

        Page<Event> page = events.findAll(Specification.allOf(specs), pageable);       // venue nạp cùng câu SQL
        // Organizer của cả trang lấy bằng 1 câu (WHERE id IN ...), không N+1
        Map<UUID, OrganizerInfo> organizers = organizerInfos(
                page.getContent().stream().map(Event::getOrganizerId).collect(Collectors.toSet()));
        return PageResponse.from(page.map(e -> new AdminEventSummary(e.getId(), e.getTitle(), e.getVenue().getName(),
                e.getVenue().getCity(), e.getStartsAt(), e.getStatus(), organizers.get(e.getOrganizerId()))));
    }

    @Transactional(readOnly = true)
    AdminEventDetail detail(UUID eventId) {
        return toDetail(load(eventId));
    }

    /** Buộc huỷ sự kiện vi phạm. Dùng lại Event.cancel() (đã huỷ rồi → 409). Hoàn tiền: Mốc 4 (Task 4.4). */
    @Transactional
    AdminEventDetail cancel(UUID eventId) {
        Event event = load(eventId);
        event.cancel(clock.instant());
        events.flush();
        publisher.publishEvent(new EventCancelled(eventId));
        return toDetail(event);
    }

    private Event load(UUID eventId) {
        return events.findWithDetailsById(eventId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private AdminEventDetail toDetail(Event event) {
        return new AdminEventDetail(mapper.toResponse(event, ticketTypes.findByEventIdOrderByPriceAsc(event.getId())),
                organizerInfos(Set.of(event.getOrganizerId())).get(event.getOrganizerId()));
    }

    private Map<UUID, OrganizerInfo> organizerInfos(Set<UUID> ids) {
        return users.findAllById(ids).stream().collect(Collectors.toMap(User::getId,
                u -> new OrganizerInfo(u.getId(), u.getEmail(), u.getFullName()), (a, b) -> a));
    }
}
