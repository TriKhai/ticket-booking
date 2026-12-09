package com.ticketbooking.booking;

import java.util.UUID;

/**
 * Booking chuyển sang REFUNDED: tiền đã thu nhưng phải trả lại.
 * reason: EVENT_CANCELLED | SOLD_OUT_AFTER_EXPIRY | CANCELLED_BEFORE_PAYMENT.
 */
public record BookingRefunded(UUID bookingId, UUID userId, String reason) {}