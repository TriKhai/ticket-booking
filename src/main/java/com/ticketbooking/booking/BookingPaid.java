package com.ticketbooking.booking;

import java.util.UUID;

/** Booking vừa chuyển sang PAID (phát trong transaction của IPN). Mốc 5: phát hành vé + ghi outbox. */
public record BookingPaid(UUID bookingId, UUID userId, UUID eventId) {}