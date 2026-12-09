package com.ticketbooking.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.ticketbooking.booking.BookingStatus;

public record BookingSummary(
    UUID id, 
    UUID eventId, 
    BookingStatus status, 
    BigDecimal totalAmount,
    Instant holdExpiresAt, 
    Instant createdAt
) {}