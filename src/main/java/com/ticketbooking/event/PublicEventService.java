package com.ticketbooking.event;


import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.common.web.PageResponse;
import com.ticketbooking.event.dto.EventSummary;
import com.ticketbooking.event.dto.PublicEventDetail;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PublicEventService {

    private final EventRepository events;
    private final TicketTypeRepository ticketTypes;
    private final Clock clock;

    private final EventMapper mapper;

    PublicEventService(EventRepository events, TicketTypeRepository ticketTypes, Clock clock, EventMapper mapper) {
        this.events = events;
        this.ticketTypes = ticketTypes;
        this.clock = clock;

        this.mapper = mapper;
    }

    /**
     * Tổng cộng 3 câu SQL cho mỗi trang, bất kể trang có bao nhiêu event:
     * 1) trang event (+ JOIN venue)  2) count(*)  3) ticket_types WHERE event_id IN (...)
     */
    @Transactional(readOnly = true)
    PageResponse<EventSummary> search(EventSearchCriteria criteria, Pageable pageable) {
        Pageable safe = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                EventSorts.validated(pageable.getSort()));
        Page<Event> page = events.findAll(EventSpecifications.matching(criteria), safe);

        List<UUID> ids = page.getContent().stream().map(Event::getId).toList();
        Map<UUID, List<TicketType>> typesByEvent = ids.isEmpty() ? Map.of()
                : ticketTypes.findByEventIdIn(ids).stream().collect(Collectors.groupingBy(TicketType::getEventId));

        Instant now = clock.instant();
        // return PageResponse.from(page.map(e -> EventDtos.publicSummary(e, typesByEvent.getOrDefault(e.getId(), List.of()), now)));
        return PageResponse.from(page.map(e -> mapper.toPublicSummary(e, typesByEvent.getOrDefault(e.getId(), List.of()), now)));
    }

    /** DRAFT / CANCELLED / không tồn tại đều trả 404: công chúng chỉ thấy event đã PUBLISHED. */
    @Transactional(readOnly = true)
    PublicEventDetail detail(UUID id) {
        Event event = events.findWithDetailsById(id)
                .filter(e -> e.getStatus() == EventStatus.PUBLISHED)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        // return EventDtos.publicDetail(event, ticketTypes.findByEventIdOrderByPriceAsc(id), clock.instant());
        return mapper.toPublicDetail(event, ticketTypes.findByEventIdOrderByPriceAsc(id), clock.instant());
    }
}