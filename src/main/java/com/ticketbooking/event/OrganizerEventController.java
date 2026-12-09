package com.ticketbooking.event;

import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ticketbooking.common.web.PageResponse;
import com.ticketbooking.event.dto.EventRequest;
import com.ticketbooking.event.dto.EventResponse;
import com.ticketbooking.event.dto.OrganizerEventSummary;
import com.ticketbooking.event.dto.QuantityChangeRequest;
import com.ticketbooking.event.dto.TicketTypeRequest;
import com.ticketbooking.event.dto.TicketTypeResponse;
import com.ticketbooking.event.dto.TicketTypeUpdateRequest;

import jakarta.validation.Valid;

@RestController 
@RequestMapping("/api/v1/organizer/events")
@PreAuthorize("hasRole('ORGANIZER')")
class OrganizerEventController {
    private final OrganizerEventService service;

    OrganizerEventController(OrganizerEventService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    EventResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EventRequest req) {
        return service.create(currentUser(jwt), req);
    }

    /** GET /organizer/events?status=DRAFT&q=nhạc – cả hai tham số đều tuỳ chọn. */
    @GetMapping
    PageResponse<OrganizerEventSummary> mine(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "startsAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.myEvents(currentUser(jwt), status, q, pageable);
    }

    /** Chỉ xoá được sự kiện DRAFT. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteDraft(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.deleteDraft(currentUser(jwt), id);
    }

    @GetMapping("/{id}")
    EventResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.get(currentUser(jwt), id);
    }

    @PutMapping("/{id}")
    EventResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody EventRequest req) {
        return service.update(currentUser(jwt), id, req);
    }

    @PostMapping("/{id}/publish")
    EventResponse publish(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.publish(currentUser(jwt), id);
    }

    @PostMapping("/{id}/cancel")
    EventResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.cancel(currentUser(jwt), id);
    }

    @PostMapping("/{id}/ticket-types")
    @ResponseStatus(HttpStatus.CREATED)
    TicketTypeResponse addTicketType(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                     @Valid @RequestBody TicketTypeRequest req) {
        return service.addTicketType(currentUser(jwt), id, req);
    }

    @PatchMapping("/{id}/ticket-types/{ticketTypeId}/quantity")
    TicketTypeResponse changeQuantity(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                      @PathVariable UUID ticketTypeId, @Valid @RequestBody QuantityChangeRequest req) {
        return service.changeQuantity(currentUser(jwt), id, ticketTypeId, req.delta());
    }



    @PutMapping("/{id}/ticket-types/{ticketTypeId}")
    TicketTypeResponse updateTicketType(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                        @PathVariable UUID ticketTypeId, @Valid @RequestBody TicketTypeUpdateRequest req) {
        return service.updateTicketType(currentUser(jwt), id, ticketTypeId, req);
    }

    @DeleteMapping("/{id}/ticket-types/{ticketTypeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteTicketType(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID ticketTypeId) {
        service.deleteTicketType(currentUser(jwt), id, ticketTypeId);
    }

    /** User hiện tại CHỈ lấy từ JWT (quy ước bắt buộc trong README). */
    private static UUID currentUser(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
