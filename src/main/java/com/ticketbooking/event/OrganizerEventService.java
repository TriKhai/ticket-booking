package com.ticketbooking.event;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.common.web.PageResponse;
import com.ticketbooking.event.dto.EventRequest;
import com.ticketbooking.event.dto.EventResponse;
import com.ticketbooking.event.dto.OrganizerEventSummary;
import com.ticketbooking.event.dto.TicketTypeRequest;
import com.ticketbooking.event.dto.TicketTypeResponse;

@Service 
class OrganizerEventService {
    private final EventRepository events;
    private final TicketTypeRepository ticketTypes;
    private final CatalogService catalog;
    private final Clock clock;
    private final EventMapper mapper;
    private EventAccessService access;

    OrganizerEventService(EventRepository events, TicketTypeRepository ticketTypes, CatalogService catalog, Clock clock, EventMapper mapper, EventAccessService access) {
        this.events = events;
        this.ticketTypes = ticketTypes;
        this.catalog = catalog;
        this.clock = clock;
        this.mapper = mapper;
        this.access = access;
    }

    @Transactional 
    EventResponse create(UUID organizerId, EventRequest req) {
        assertDistinctNames(req.ticketTypesOrEmpty());
        Event event = Event.draft(organizerId, req.title(), req.description(),
                catalog.requireVenue(req.venueId()), catalog.requireCategories(req.categoryIds()),
                req.startsAt(), req.saleStartsAt(), req.saleEndsAt(), clock.instant());
        events.save(event);
        List<TicketType> types = req.ticketTypesOrEmpty().stream()
            .map(t -> new TicketType(event.getId(), t.name(), t.price(), t.totalQuantity(), t.maxPerOrder())).toList();
        ticketTypes.saveAll(types);
        // return EventDtos.detail(event, types);     
        return mapper.toResponse(event, types);     
    }

    @Transactional(readOnly = true)
    PageResponse<OrganizerEventSummary> myEvents(UUID organizerId, Pageable pageable) {
        // return PageResponse.from(events.findByOrganizerId(organizerId, pageable).map(EventDtos::summary));
        return PageResponse.from(events.findByOrganizerId(organizerId, pageable).map(mapper::toOrganizerSummary));
    }

    @Transactional(readOnly = true)
    EventResponse get(UUID organizerId, UUID eventId) {
        Event event = loadOwned(organizerId, eventId);
        // return EventDtos.detail(event, ticketTypes.findByEventIdOrderByPriceAsc(eventId));
        return mapper.toResponse(event, ticketTypes.findByEventIdOrderByPriceAsc(eventId));
    }

    @Transactional 
    EventResponse update(UUID organizerId, UUID eventId, EventRequest req) {
        if (req.version() == null) {
            throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION, "Thiếu version của bản đang sửa");
        }

        Event event = loadOwned(organizerId, eventId);
        event.update(req.version(), req.title(), req.description(),
                catalog.requireVenue(req.venueId()), catalog.requireCategories(req.categoryIds()),
                req.startsAt(), req.saleStartsAt(), req.saleEndsAt(), clock.instant());
        events.flush();                               // flush để version tăng ngay, trả về client đúng version mới
        // return EventDtos.detail(event, ticketTypes.findByEventIdOrderByPriceAsc(eventId));
        return mapper.toResponse(event, ticketTypes.findByEventIdOrderByPriceAsc(eventId));
    }

    @Transactional
    EventResponse publish(UUID organizerId, UUID eventId) {
        Event event = loadOwned(organizerId, eventId);
        event.publish(ticketTypes.countByEventId(eventId), clock.instant());
        events.flush();
        // return EventDtos.detail(event, ticketTypes.findByEventIdOrderByPriceAsc(eventId));
        return mapper.toResponse(event, ticketTypes.findByEventIdOrderByPriceAsc(eventId));
    }

    @Transactional
    EventResponse cancel(UUID organizerId, UUID eventId) {
        Event event = loadOwned(organizerId, eventId);
        event.cancel(clock.instant());
        events.flush();
        // return EventDtos.detail(event, ticketTypes.findByEventIdOrderByPriceAsc(eventId));
        return mapper.toResponse(event, ticketTypes.findByEventIdOrderByPriceAsc(eventId));
    }

    @Transactional
    TicketTypeResponse addTicketType(UUID organizerId, UUID eventId, TicketTypeRequest req) {
        Event event = loadOwned(organizerId, eventId);
        event.assertEditable(clock.instant());
        if (ticketTypes.existsByEventIdAndNameIgnoreCase(eventId, req.name().trim())) {
            throw new BusinessException(ErrorCode.TICKET_TYPE_NAME_DUPLICATED);
        }
        TicketType type = ticketTypes.save(
                new TicketType(eventId, req.name(), req.price(), req.totalQuantity(), req.maxPerOrder()));
        // return EventDtos.ticketType(type);
        return mapper.toResponse(type);
    }

    @Transactional
    TicketTypeResponse changeQuantity(UUID organizerId, UUID eventId, UUID ticketTypeId, int delta) {
        Event event = loadOwned(organizerId, eventId);
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new BusinessException(ErrorCode.EVENT_NOT_EDITABLE);
        }
        TicketType type = ticketTypes.findById(ticketTypeId)
                .filter(t -> t.getEventId().equals(eventId))       // hạng vé phải thuộc đúng event này
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (ticketTypes.adjustQuantity(type.getId(), delta) == 0) {
            throw new BusinessException(ErrorCode.QUANTITY_BELOW_SOLD);
        }
        // return EventDtos.ticketType(ticketTypes.findById(ticketTypeId).orElseThrow());
        return mapper.toResponse(ticketTypes.findById(ticketTypeId).orElseThrow());
    }

    /** Không tồn tại và "không phải của bạn" đều trả 404: không để lộ event của người khác có tồn tại. */
    private Event loadOwned(UUID organizerId, UUID eventId) {
        // return events.findWithDetailsById(eventId)
        //         .filter(e -> e.isOwnedBy(organizerId))
        //         .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        return access.requireOwned(organizerId, eventId);
    }

    private static void assertDistinctNames(List<TicketTypeRequest> types) {
        Set<String> seen = new HashSet<>();
        for (TicketTypeRequest t : types) {
            if (!seen.add(t.name().trim().toLowerCase())) {
                throw new BusinessException(ErrorCode.TICKET_TYPE_NAME_DUPLICATED);
            }
        }
    }
    
}
