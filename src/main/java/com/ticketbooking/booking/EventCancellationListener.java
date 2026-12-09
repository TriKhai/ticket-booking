package com.ticketbooking.booking;


import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.ticketbooking.event.EventCancelled;

/**
 * Task 4.4: sự kiện bị huỷ → booking PAID thành REFUNDED (+ báo cho module khác: hoàn tiền, huỷ vé, email),
 * booking HELD thành CANCELLED và nhả vé.
 * @EventListener (đồng bộ) → chạy TRONG transaction huỷ sự kiện: lỗi ở đây thì huỷ sự kiện cũng rollback.
 */
@Component
class EventCancellationListener {
    private final BookingRepository bookings;
    private final BookingExpiryService expiry;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    EventCancellationListener(BookingRepository bookings, BookingExpiryService expiry,
                              ApplicationEventPublisher events, Clock clock) {
        this.bookings = bookings;
        this.expiry = expiry;
        this.events = events;
        this.clock = clock;
    }

    @EventListener
    void onEventCancelled(EventCancelled event) {
        Instant now = clock.instant();
        for (UUID id : bookings.findIdsByEventAndStatus(event.eventId(), "HELD")) {
            expiry.releaseIfHeld(id, BookingStatus.CANCELLED, now);       // thua job/IPN → bỏ qua, không lỗi
        }
        for (UUID id : bookings.findIdsByEventAndStatus(event.eventId(), "PAID")) {
            if (bookings.transition(id, "PAID", "REFUNDED", now) == 1) {
                UUID userId = bookings.findSnapshot(id).orElseThrow().userId();
                events.publishEvent(new BookingRefunded(id, userId, "EVENT_CANCELLED"));
            }
        }
    }
}