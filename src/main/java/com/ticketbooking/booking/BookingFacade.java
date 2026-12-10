package com.ticketbooking.booking;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.ticketbooking.booking.dto.HoldResult;

/** CỐ Ý KHÔNG @Transactional: bắt lỗi SAU KHI transaction của service đã rollback xong. */
@Service
class BookingFacade {
    private final BookingService service;

    BookingFacade(BookingService service) {
        this.service = service;
    }

    HoldResult hold(UUID userId, String key, HoldRequest req) {
        try {
            return service.hold(userId, key, req);
        } catch (DataIntegrityViolationException e) {
            // Thua cuộc đua cùng key → đọc booking của bên thắng trong transaction MỚI.
            // Lúc này bên thắng chắc chắn đã COMMIT: Postgres bắt request thua chờ tới khi bên thắng xong.
            return service.findReplay(userId, key, req).orElseThrow(() -> e);   // không phải lỗi key → ném lại
        }
    }
}