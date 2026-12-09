package com.ticketbooking.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ticketbooking.booking.BookingStatus;

public record BookingResponse(
    UUID id, 
    UUID eventId, 
    BookingStatus status, 
    BigDecimal totalAmount,
    Instant holdExpiresAt, 
    Instant createdAt, 
    List<Item> items
) {
    public record Item(UUID ticketTypeId, int quantity, BigDecimal unitPrice) {}
}
