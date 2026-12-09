package com.ticketbooking.ticket;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.ticketbooking.booking.BookingPaid;
import com.ticketbooking.booking.BookingPayments;
import com.ticketbooking.booking.BookingRefunded;
import com.ticketbooking.booking.dto.BookingLine;
import com.ticketbooking.common.outbox.OutboxWriter;
import com.ticketbooking.user.User;
import com.ticketbooking.user.UserRepository;

/**
 * Task 5.1: booking PAID → phát hành vé + ghi outbox gửi email.
 * @EventListener ĐỒNG BỘ → chạy trong transaction IPN: lỗi phát hành vé thì PAID cũng rollback,
 * VNPay nhận 99 và gọi lại → không bao giờ có "đã trả tiền mà không có vé".
 */
@Component
class TicketIssuer {
    private final TicketRepository tickets;
    private final TicketCodec codec;
    private final BookingPayments bookings;
    private final UserRepository users;
    private final OutboxWriter outbox;
    private final Clock clock;

    TicketIssuer(TicketRepository tickets, TicketCodec codec, BookingPayments bookings, UserRepository users,
                 OutboxWriter outbox, Clock clock) {
        this.tickets = tickets;
        this.codec = codec;
        this.bookings = bookings;
        this.users = users;
        this.outbox = outbox;
        this.clock = clock;
    }

    @EventListener
    void onPaid(BookingPaid event) {
        Instant now = clock.instant();
        List<Ticket> issued = new ArrayList<>();
        for (BookingLine line : bookings.lines(event.bookingId())) {
            for (int i = 0; i < line.quantity(); i++) {
                issued.add(Ticket.issue(event.bookingId(), line.ticketTypeId(), codec, now));
            }
        }
        tickets.saveAllAndFlush(issued);

        List<TicketView> views = tickets.findViewsByBooking(event.bookingId());
        User user = users.findById(event.userId()).orElseThrow();
        outbox.add("BOOKING", event.bookingId(), TicketsIssuedEmailHandler.TYPE, new TicketsIssuedPayload(
                event.bookingId(), user.getEmail(), user.getFullName(), views.getFirst().getEventTitle(),
                views.stream().map(v -> new TicketsIssuedPayload.Line(v.getId(), v.getTicketTypeName(), v.getCode()))
                        .toList()));
    }

    /** Booking hoàn tiền → huỷ vé chưa dùng + email báo hoàn tiền. */
    @EventListener
    void onRefunded(BookingRefunded event) {
        tickets.voidByBooking(event.bookingId());
        User user = users.findById(event.userId()).orElseThrow();
        outbox.add("BOOKING", event.bookingId(), RefundEmailHandler.TYPE,
                new RefundPayload(event.bookingId(), user.getEmail(), user.getFullName(), event.reason()));
    }
}