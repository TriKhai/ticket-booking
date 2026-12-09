package com.ticketbooking.event;

import java.util.UUID;

/**
 * Phát ra khi sự kiện bị huỷ (organizer hoặc admin), TRONG transaction huỷ.
 * Module booking lắng nghe để hoàn tiền booking PAID và nhả booking HELD (Task 4.4).
 * Module event không cần biết booking tồn tại → không phụ thuộc ngược.
 */
public record EventCancelled(UUID eventId) {}