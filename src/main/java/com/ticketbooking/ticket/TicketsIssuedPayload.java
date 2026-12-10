package com.ticketbooking.ticket;

import java.util.List;
import java.util.UUID;

/**
 * Nội dung dòng outbox TICKETS_ISSUED. Chụp lại email + mã vé NGAY lúc phát hành
 * → lúc gửi không phải query lại (user có đổi email sau đó cũng không gửi nhầm vé cho email mới).
 */
record TicketsIssuedPayload(UUID bookingId, String email, String fullName, String eventTitle, List<Line> tickets) {
    record Line(UUID ticketId, String ticketTypeName, String code) {}
}