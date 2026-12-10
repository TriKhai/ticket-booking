package com.ticketbooking.ticket;

import java.time.Instant;
import java.util.UUID;

/**
 * Interface projection: Spring Data tự tạo object từ kết quả native query, tên getter khớp alias cột
 * (vd "AS eventTitle" → getEventTitle()). Gom thông tin từ tickets + bookings + ticket_types + events.
 */
interface TicketView {
    UUID getId();
    UUID getBookingId();
    UUID getUserId();
    UUID getEventId();
    String getEventTitle();
    Instant getStartsAt();
    String getTicketTypeName();
    String getCode();
    String getStatus();
    Instant getCheckedInAt();
}