package com.ticketbooking.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Thông tin module payment cần để tạo link thanh toán. Không lộ entity Booking ra ngoài module. */
public record PayableBooking(UUID id, BigDecimal totalAmount, Instant holdExpiresAt) {}