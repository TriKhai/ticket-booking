package com.ticketbooking.ticket;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.event.EventAccessService;
import com.ticketbooking.ticket.dto.CheckinResponse;

/** Task 5.2: soát vé tại cổng. */
@Service
class CheckinService {
    private final TicketRepository tickets;
    private final TicketCodec codec;
    private final EventAccessService access;
    private final Clock clock;

    CheckinService(TicketRepository tickets, TicketCodec codec, EventAccessService access, Clock clock) {
        this.tickets = tickets;
        this.codec = codec;
        this.access = access;
        this.clock = clock;
    }

    @Transactional
    CheckinResponse checkIn(UUID scannerId, UUID eventId, String code) {
        // 1. Kiểm quyền TRƯỚC: người không có quyền không được biết vé có hợp lệ hay không.
        if (!access.canScanTickets(eventId, scannerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không được phân công soát vé sự kiện này");
        }
        // 2. Kiểm HMAC: mã giả / sửa 1 ký tự → từ chối ngay, chưa cần đụng DB.
        UUID ticketId = codec.decode(code).orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TICKET));
        TicketView t = tickets.findView(ticketId).orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TICKET));
        // 3. Vé đúng nhưng của sự kiện khác (đi nhầm cổng).
        if (!t.getEventId().equals(eventId)) {
            throw new BusinessException(ErrorCode.TICKET_WRONG_EVENT);
        }
        // 4. UPDATE có điều kiện: 2 cổng quét cùng 1 vé cùng lúc → chỉ 1 bên được 1 dòng.
        Instant now = clock.instant();
        if (tickets.checkIn(ticketId, now) == 1) {
            return new CheckinResponse(ticketId, t.getTicketTypeName(), now);
        }
        TicketView after = tickets.findView(ticketId).orElseThrow();
        if (TicketStatus.VOIDED.name().equals(after.getStatus())) {
            throw new BusinessException(ErrorCode.TICKET_VOIDED);
        }
        throw new BusinessException(ErrorCode.ALREADY_CHECKED_IN, "Vé đã được soát lúc " + after.getCheckedInAt());
    }
}