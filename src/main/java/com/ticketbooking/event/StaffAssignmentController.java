package com.ticketbooking.event;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ticketbooking.event.dto.EventResponse;
import com.ticketbooking.event.dto.OrganizerEventSummary;
import com.ticketbooking.event.dto.StaffAssignmentRequest;
import com.ticketbooking.event.dto.StaffCandidate;
import com.ticketbooking.event.dto.StaffResponse;

import jakarta.validation.Valid;

@RestController 
@RequestMapping("/api/v1")
class StaffAssignmentController {
    private final StaffAssignmentService service;

    StaffAssignmentController(
        StaffAssignmentService service
    ) {
        this.service = service;
    }

    @GetMapping("/organizer/events/{id}/staff")
    @PreAuthorize("hasRole('ORGANIZER')")
    List<StaffResponse> list(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable UUID id
    ) {
        return service.list(currentUser(jwt), id);
    }

    @PutMapping("/organizer/events/{id}/staff")
    @PreAuthorize("hasRole('ORGANIZER')")
    List<StaffResponse> replace(
        @AuthenticationPrincipal Jwt jwt, 
        @PathVariable UUID id,
        @Valid @RequestBody StaffAssignmentRequest req) {
        
        return service.replace(currentUser(jwt), id, req.userIds());
    }

    @GetMapping("/staff/events")
    @PreAuthorize("hasRole('STAFF')")
    List<OrganizerEventSummary> myEvents(@AuthenticationPrincipal Jwt jwt) {
        return service.myAssignedEvents(currentUser(jwt));
    }

    /** Organizer tìm STAFF để phân công: GET /organizer/staff?q=an → tối đa 20 người. */
    @GetMapping("/organizer/staff")
    @PreAuthorize("hasRole('ORGANIZER')")
    List<StaffCandidate> staffCandidates(@RequestParam(required = false) String q) {
        return service.staffCandidates(q);
    }

    @GetMapping("/staff/events/{id}")
    @PreAuthorize("hasRole('STAFF')")
    EventResponse myEvent(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.assignedEventDetail(currentUser(jwt), id);
    }

    private static UUID currentUser(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
