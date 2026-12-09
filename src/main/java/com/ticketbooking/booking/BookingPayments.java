package com.ticketbooking.booking;


import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.booking.dto.BookingLine;
import com.ticketbooking.booking.dto.BookingSnapshot;
import com.ticketbooking.booking.dto.PayableBooking;
import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.event.TicketInventory;

/**
 * Cửa PUBLIC duy nhất module payment được gọi vào booking (giống TicketInventory của event).
 * Mọi đổi trạng thái vẫn bằng UPDATE có điều kiện → IPN, job hết hạn, user huỷ tranh nhau thì chỉ 1 bên thắng.
 */
@Service
public class BookingPayments {
    private final BookingRepository bookings;
    private final TicketInventory inventory;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    BookingPayments(BookingRepository bookings, TicketInventory inventory, ApplicationEventPublisher events,
                    Clock clock) {
        this.bookings = bookings;
        this.inventory = inventory;
        this.events = events;
        this.clock = clock;
    }

    /** Chủ booking + đang HELD + chưa hết hạn mới được lấy link thanh toán. */
    @Transactional(readOnly = true)
    public PayableBooking requirePayable(UUID userId, UUID bookingId) {
        Booking b = bookings.findByIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (b.getStatus() != BookingStatus.HELD || !b.getHoldExpiresAt().isAfter(clock.instant())) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_PAYABLE);
        }
        return new PayableBooking(b.getId(), b.getTotalAmount(), b.getHoldExpiresAt());
    }

    @Transactional(readOnly = true)
    public Optional<BookingSnapshot> find(UUID bookingId) {
        return bookings.findSnapshot(bookingId);
    }

    /**
     * Cổng thanh toán báo "đã trả tiền". PHẢI chạy trong transaction của người gọi (cùng lúc ghi payments).
     * <ol>
     *   <li>HELD → PAID: thắng cuộc đua với job hết hạn / user huỷ → xong.</li>
     *   <li>0 dòng → đọc lại trạng thái: EXPIRED thì thử giữ lại vé (thanh toán đến muộn);
     *       hết vé hoặc khách đã huỷ → REFUNDED.</li>
     * </ol>
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public PaidResult markPaid(UUID bookingId) {
        Instant now = clock.instant();
        if (bookings.transition(bookingId, "HELD", "PAID", now) == 1) {
            return paid(bookingId, PaidResult.PAID);
        }
        BookingSnapshot b = bookings.findSnapshot(bookingId)
                .orElseThrow(() -> new IllegalStateException("Booking biến mất: " + bookingId));
        return switch (b.status()) {
            case EXPIRED -> retakeTickets(b, now);
            case CANCELLED -> refund(b, "CANCELLED", "CANCELLED_BEFORE_PAYMENT", now);
            case PAID, REFUNDED -> PaidResult.ALREADY_FINAL;
            case HELD -> throw new IllegalStateException("Booking vẫn HELD sau UPDATE: " + bookingId);
        };
    }

    /** Thanh toán đến sau khi job đã nhả vé: còn vé thì trừ lại (theo thứ tự id) rồi PAID, hết thì hoàn tiền. */
    private PaidResult retakeTickets(BookingSnapshot b, Instant now) {
        TreeMap<UUID, Integer> items = new TreeMap<>();
        for (ItemQty i : bookings.findItemQuantities(b.id())) {
            items.put(i.ticketTypeId(), i.quantity());
        }
        if (!inventory.tryReserveAll(items)) {
            return refund(b, "EXPIRED", "SOLD_OUT_AFTER_EXPIRY", now);
        }
        if (bookings.transition(b.id(), "EXPIRED", "PAID", now) != 1) {
            // Không xảy ra: chỉ IPN đổi được EXPIRED, và IPN cùng giao dịch đã bị UNIQUE payments chặn.
            throw new IllegalStateException("Không chuyển được EXPIRED → PAID: " + b.id());
        }
        return paid(b.id(), PaidResult.PAID_LATE);
    }

    private PaidResult paid(UUID bookingId, PaidResult result) {
        BookingSnapshot b = bookings.findSnapshot(bookingId).orElseThrow();
        events.publishEvent(new BookingPaid(b.id(), b.userId(), b.eventId()));
        return result;
    }

    private PaidResult refund(BookingSnapshot b, String from, String reason, Instant now) {
        if (bookings.transition(b.id(), from, "REFUNDED", now) != 1) {
            throw new IllegalStateException("Không chuyển được " + from + " → REFUNDED: " + b.id());
        }
        events.publishEvent(new BookingRefunded(b.id(), b.userId(), reason));
        return PaidResult.REFUNDED;
    }

    /** Mốc 5: các dòng của booking để phát hành vé (gọi trong transaction IPN, sau khi PAID). */
    @Transactional(readOnly = true)
    public List<BookingLine> lines(UUID bookingId) {
        return bookings.findItemQuantities(bookingId).stream()
                .map(i -> new BookingLine(i.ticketTypeId(), i.quantity()))
                .toList();
    }
}