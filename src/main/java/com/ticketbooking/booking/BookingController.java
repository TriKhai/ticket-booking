package com.ticketbooking.booking;

import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ticketbooking.booking.dto.BookingResponse;
import com.ticketbooking.booking.dto.BookingSummary;
import com.ticketbooking.booking.dto.HoldResult;
import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.common.web.PageResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/bookings")
class BookingController {

    private final BookingFacade facade;
    private final BookingService service;

    BookingController(BookingFacade facade, BookingService service) {
        this.facade = facade;
        this.service = service;
    }

    @PostMapping
    ResponseEntity<BookingResponse> hold(@AuthenticationPrincipal Jwt jwt,
                                         @RequestHeader("Idempotency-Key") String key,
                                         @Valid @RequestBody HoldRequest req) {
        if (key.isBlank() || key.length() > 64) {
            throw new BusinessException(ErrorCode.INVALID_PARAMETER, "Idempotency-Key phải từ 1 đến 64 ký tự");
        }
        HoldResult r = facade.hold(currentUser(jwt), key, req);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.booking());
    }

    @GetMapping("/me")
    PageResponse<BookingSummary> mine(@AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.from(service.myBookings(currentUser(jwt), pageable));
    }

    @GetMapping("/{id}")
    BookingResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.get(currentUser(jwt), id);
    }

    @PostMapping("/{id}/cancel")
    BookingResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.cancel(currentUser(jwt), id);
    }

    private static UUID currentUser(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
