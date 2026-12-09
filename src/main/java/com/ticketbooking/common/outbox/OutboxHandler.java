package com.ticketbooking.common.outbox;

/**
 * Mỗi loại sự kiện (TICKETS_ISSUED, BOOKING_REFUNDED...) có 1 handler.
 * Module nào cần gửi gì thì tự viết handler – common/outbox không biết gì về vé hay booking.
 * Ném exception = gửi lỗi → outbox tự hẹn gửi lại.
 */
public interface OutboxHandler {

    String eventType();

    void handle(OutboxMessage message) throws Exception;
}