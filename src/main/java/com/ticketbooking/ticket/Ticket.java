package com.ticketbooking.ticket;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 1 vé = 1 người vào cổng. Booking mua 3 vé hạng VIP → 3 dòng tickets. */
@Entity
@Table(name = "tickets")
class Ticket {
    @Id
    private UUID id;

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "ticket_type_id", nullable = false, updatable = false)
    private UUID ticketTypeId;

    @Column(nullable = false, length = 64, updatable = false)
    private String code;

    /** updatable = false: trạng thái CHỈ đổi bằng UPDATE có điều kiện (soát vé / huỷ), không qua entity. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private TicketStatus status;

    @Column(name = "checked_in_at", updatable = false)
    private Instant checkedInAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Ticket() {}

    static Ticket issue(UUID bookingId, UUID ticketTypeId, TicketCodec codec, Instant now) {
        Ticket t = new Ticket();
        t.id = UUID.randomUUID();
        t.bookingId = bookingId;
        t.ticketTypeId = ticketTypeId;
        t.code = codec.encode(t.id);          // mã phụ thuộc id → tạo id trước
        t.status = TicketStatus.ISSUED;
        t.createdAt = now;
        return t;
    }

    UUID getId() { return id; }
    String getCode() { return code; }
}