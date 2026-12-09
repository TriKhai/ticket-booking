package com.ticketbooking.ticket;

import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.ticketbooking.common.web.PageResponse;
import com.ticketbooking.ticket.dto.CheckinRequest;
import com.ticketbooking.ticket.dto.CheckinResponse;
import com.ticketbooking.ticket.dto.TicketResponse;

import jakarta.validation.Valid;

@RestController
class TicketController {
    private final TicketService tickets;
    private final CheckinService checkin;

    TicketController(TicketService tickets, CheckinService checkin) {
        this.tickets = tickets;
        this.checkin = checkin;
    }

    @GetMapping("/api/v1/tickets/me")
    PageResponse<TicketResponse> mine(@AuthenticationPrincipal Jwt jwt, @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.from(tickets.mine(currentUser(jwt), pageable));
    }

    @GetMapping(value = "/api/v1/tickets/{id}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    ResponseEntity<byte[]> qr(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(tickets.qrPng(currentUser(jwt), id));
    }

    /** ORGANIZER chủ event hoặc STAFF được phân công (kiểm chi tiết trong CheckinService). */
    @PreAuthorize("hasAnyRole('ORGANIZER', 'STAFF')")
    @PostMapping("/api/v1/checkin")
    CheckinResponse checkIn(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CheckinRequest req) {
        return checkin.checkIn(currentUser(jwt), req.eventId(), req.code());
    }

    private static UUID currentUser(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}