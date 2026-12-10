package com.ticketbooking.booking.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.ticketbooking.booking.BookingStatus;

/** Ảnh chụp trạng thái booking ĐỌC MỚI TỪ DB (dùng khi xử lý IPN). */
public record BookingSnapshot(UUID id, UUID userId, UUID eventId, BookingStatus status, BigDecimal totalAmount) {}