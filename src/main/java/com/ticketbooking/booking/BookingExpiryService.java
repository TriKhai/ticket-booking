package com.ticketbooking.booking;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.event.TicketInventory;

@Service
class BookingExpiryService {
    static final int BATCH = 100;

    private final BookingRepository bookings;
    private final TicketInventory inventory;
    private final Clock clock;

    BookingExpiryService(BookingRepository bookings, TicketInventory inventory, Clock clock) {
        this.bookings = bookings;
        this.inventory = inventory;
        this.clock = clock;
    }

    /** Xử lý 1 lô trong 1 transaction NGẮN. Trả số booking đã hết hạn. */
    @Transactional
    int expireBatch() {
        Instant now = clock.instant();
        List<UUID> ids = bookings.lockExpiredBatch(now, BATCH);          // FOR UPDATE SKIP LOCKED
        for (UUID id : ids) {
            releaseIfHeld(id, BookingStatus.EXPIRED, now);   // gọi nội bộ: đã ở trong transaction của expireBatch
        }
        return ids.size();     // trả số dòng LẤY ĐƯỢC để job biết còn lô tiếp không
    }

    /**
     * Dùng chung cho hết hạn (job) và huỷ (user).
     * UPDATE ... WHERE status='HELD' trả 1 → mình thắng → nhả vé. Trả 0 → bên khác (thanh toán,
     * job khác, user huỷ) đã đổi trạng thái trước → KHÔNG nhả (tránh nhả 2 lần).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    boolean releaseIfHeld(UUID bookingId, BookingStatus to, Instant now) {
        if (bookings.transitionFromHeld(bookingId, to.name(), now) == 0) {
            return false;
        }
        for (ItemQty item : bookings.findItemQuantities(bookingId)) {
            inventory.release(item.ticketTypeId(), item.quantity());
        }
        return true;
    }
}
