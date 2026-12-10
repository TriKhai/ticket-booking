package com.ticketbooking.event;

import com.ticketbooking.common.web.PageResponse;
import com.ticketbooking.event.dto.AdminEventDetail;
import com.ticketbooking.event.dto.AdminEventSummary;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** /api/v1/admin/** đã yêu cầu ROLE_ADMIN trong SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/events")
class AdminEventController {
    private final AdminEventService service;

    AdminEventController(AdminEventService service) {
        this.service = service;
    }

    /** GET /admin/events?q=&status=&organizerId=&from=2027-01-01T00:00:00Z&to=...&page=&size= */
    @GetMapping
    PageResponse<AdminEventSummary> search(@RequestParam(required = false) String q,
                                           @RequestParam(required = false) EventStatus status,
                                           @RequestParam(required = false) UUID organizerId,
                                           @RequestParam(required = false) Instant from,
                                           @RequestParam(required = false) Instant to,
                                           @PageableDefault(size = 20, sort = "startsAt", direction = Sort.Direction.DESC)
                                           Pageable pageable) {
        return service.search(q, status, organizerId, from, to, pageable);
    }

    @GetMapping("/{id}")
    AdminEventDetail detail(@PathVariable UUID id) {
        return service.detail(id);
    }

    @PostMapping("/{id}/cancel")
    AdminEventDetail cancel(@PathVariable UUID id) {
        return service.cancel(id);
    }
}
