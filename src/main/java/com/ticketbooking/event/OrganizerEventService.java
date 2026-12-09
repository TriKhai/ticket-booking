package com.ticketbooking.event;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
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
import com.ticketbooking.event.dto.TicketTypeUpdateRequest;

@Service 
class OrganizerEventService {
    private final EventRepository events;
    private final TicketTypeRepository ticketTypes;
    private final CatalogService catalog;
    private final Clock clock;
    private final EventMapper mapper;
    private final EventAccessService access;
    private final ApplicationEventPublisher publisher;

    OrganizerEventService(
        EventRepository events, 
        TicketTypeRepository ticketTypes, 
        CatalogService catalog, 
        Clock clock, 
        EventMapper mapper, 
        EventAccessService access,
        ApplicationEventPublisher publisher
    ) {
        this.events = events;
        this.ticketTypes = ticketTypes;
        this.catalog = catalog;
        this.clock = clock;
        this.mapper = mapper;
        this.access = access;
        this.publisher = publisher;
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

    /** Sự kiện của tôi, lọc thêm theo trạng thái (DRAFT/PUBLISHED/CANCELLED) và từ khoá trong tiêu đề. */
    @Transactional(readOnly = true)
    PageResponse<OrganizerEventSummary> myEvents(UUID organizerId, EventStatus status, String q, Pageable pageable) {
        List<Specification<Event>> specs = new ArrayList<>();
        specs.add((root, query, cb) -> cb.equal(root.get("organizerId"), organizerId));   // luôn chỉ của mình
        if (status != null) specs.add((root, query, cb) -> cb.equal(root.get("status"), status));
        if (q != null && !q.isBlank()) specs.add(EventSpecifications.titleContains(q.trim()));
        return PageResponse.from(events.findAll(Specification.allOf(specs), pageable).map(mapper::toOrganizerSummary));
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
        // Giữ nguyên địa điểm / thể loại cũ thì vẫn sửa được, kể cả khi admin vừa ẩn chúng
        event.update(req.version(), req.title(), req.description(),
                catalog.requireVenue(req.venueId(), event.getVenue()),
                catalog.requireCategories(req.categoryIds(), event.getCategories()),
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
        publisher.publishEvent(new EventCancelled(eventId)); // hoàn tiền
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

    /**
     * Sửa tên, giá, số vé tối đa mỗi đơn. Chỉ khi event còn sửa được (DRAFT, hoặc PUBLISHED nhưng chưa mở bán):
     * đã mở bán mà đổi giá thì người mua trước và sau trả giá khác nhau cho cùng một hạng vé.
     */
    @Transactional
    TicketTypeResponse updateTicketType(UUID organizerId, UUID eventId, UUID ticketTypeId, TicketTypeUpdateRequest req) {
        Event event = loadOwned(organizerId, eventId);
        event.assertEditable(clock.instant());
        TicketType type = loadTicketType(eventId, ticketTypeId);
        if (ticketTypes.existsByEventIdAndNameIgnoreCaseAndIdNot(eventId, req.name().trim(), ticketTypeId)) {
            throw new BusinessException(ErrorCode.TICKET_TYPE_NAME_DUPLICATED);
        }
        type.update(req.name(), req.price(), req.maxPerOrder());
        ticketTypes.flush();                      // version tăng ngay; xung đột @Version → 409 tại đây
        return mapper.toResponse(type);
    }

    /**
     * Xoá hạng vé gõ nhầm: event còn sửa được và CHƯA có ai giữ/mua vé của hạng này.
     * Event đã PUBLISHED thì không được xoá hạng vé cuối cùng (publish yêu cầu ít nhất 1 hạng).
     */
    @Transactional
    void deleteTicketType(UUID organizerId, UUID eventId, UUID ticketTypeId) {
        Event event = loadOwned(organizerId, eventId);
        event.assertEditable(clock.instant());
        TicketType type = loadTicketType(eventId, ticketTypeId);
        if (!type.isUntouched()) {
            throw new BusinessException(ErrorCode.TICKET_TYPE_IN_USE);
        }
        if (event.getStatus() == EventStatus.PUBLISHED && ticketTypes.countByEventId(eventId) <= 1) {
            throw new BusinessException(ErrorCode.EVENT_HAS_NO_TICKET_TYPES, "Không thể xoá hạng vé cuối cùng của sự kiện đã công bố");
        }
        try {
            ticketTypes.delete(type);
            ticketTypes.flush();                  // booking_items (Mốc 3) còn trỏ tới → lỗi FK xảy ra TẠI ĐÂY
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.TICKET_TYPE_IN_USE);
        }
    }

    /**
     * Xoá hẳn event, CHỈ khi còn DRAFT (chưa ai thấy, chưa ai đặt). Đã công bố thì dùng huỷ (cancel).
     * Bảng nối event_categories, event_staff có ON DELETE CASCADE; ticket_types thì phải xoá trước.
     */
    @Transactional
    void deleteDraft(UUID organizerId, UUID eventId) {
        Event event = loadOwned(organizerId, eventId);
        if (event.getStatus() != EventStatus.DRAFT) {
            throw new BusinessException(ErrorCode.EVENT_NOT_EDITABLE, "Chỉ xoá được sự kiện DRAFT, sự kiện đã công bố hãy huỷ");
        }
        ticketTypes.deleteAllOfEvent(eventId);           // clearAutomatically: entity event bị detach
        events.deleteById(eventId);                       // nên xoá theo id (tự nạp lại), không truyền entity cũ
    }

    private TicketType loadTicketType(UUID eventId, UUID ticketTypeId) {
        return ticketTypes.findById(ticketTypeId)
                .filter(t -> t.getEventId().equals(eventId))       // hạng vé phải thuộc đúng event này
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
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
