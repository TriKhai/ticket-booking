package com.ticketbooking.ticket;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.ticket.dto.TicketResponse;

@Service
class TicketService {
    private final TicketRepository tickets;

    TicketService(TicketRepository tickets) {
        this.tickets = tickets;
    }

    @Transactional(readOnly = true)
    Page<TicketResponse> mine(UUID userId, Pageable pageable) {
        return tickets.findMine(userId, pageable).map(TicketService::toResponse);
    }

    /** Chỉ chủ vé – người khác nhận 404 (không lộ vé có tồn tại). */
    @Transactional(readOnly = true)
    byte[] qrPng(UUID userId, UUID ticketId) {
        TicketView t = tickets.findView(ticketId).filter(v -> v.getUserId().equals(userId))
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        return QrCodes.png(t.getCode(), 300);
    }

    static TicketResponse toResponse(TicketView v) {
        return new TicketResponse(v.getId(), v.getBookingId(), v.getEventId(), v.getEventTitle(), v.getStartsAt(),
                v.getTicketTypeName(), v.getCode(), v.getStatus(), v.getCheckedInAt());
    }
}