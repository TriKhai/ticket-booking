package com.ticketbooking.booking.dto;

import java.util.UUID;

/** 1 dòng của booking (hạng vé + số lượng) – module ticket dùng để biết phải phát hành bao nhiêu vé. */
public record BookingLine(UUID ticketTypeId, int quantity) {}