package com.ticketbooking.ticket;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface TicketRepository extends JpaRepository<Ticket, UUID> {

    String VIEW = """
            SELECT t.id, t.booking_id AS bookingId, b.user_id AS userId, e.id AS eventId, e.title AS eventTitle,
                   e.starts_at AS startsAt, tt.name AS ticketTypeName, t.code, t.status, t.checked_in_at AS checkedInAt
              FROM tickets t
              JOIN bookings b      ON b.id = t.booking_id
              JOIN ticket_types tt ON tt.id = t.ticket_type_id
              JOIN events e        ON e.id = tt.event_id
            """;

    @Query(value = VIEW + " WHERE b.user_id = :userId ORDER BY e.starts_at, t.id",
            countQuery = "SELECT count(*) FROM tickets t JOIN bookings b ON b.id = t.booking_id WHERE b.user_id = :userId",
            nativeQuery = true)
    Page<TicketView> findMine(UUID userId, Pageable pageable);

    @Query(value = VIEW + " WHERE t.id = :id", nativeQuery = true)
    Optional<TicketView> findView(UUID id);

    @Query(value = VIEW + " WHERE t.booking_id = :bookingId ORDER BY t.id", nativeQuery = true)
    List<TicketView> findViewsByBooking(UUID bookingId);

    /** Soát vé: ISSUED → CHECKED_IN. 2 cổng quét cùng lúc → chỉ 1 câu UPDATE trả 1 (giống trừ vé Mốc 3). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE tickets SET status = 'CHECKED_IN', checked_in_at = :now WHERE id = :id AND status = 'ISSUED'",
            nativeQuery = true)
    int checkIn(UUID id, Instant now);

    /** Booking bị hoàn tiền → vé chưa dùng thành VOIDED (quét sẽ bị từ chối). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE tickets SET status = 'VOIDED' WHERE booking_id = :bookingId AND status = 'ISSUED'",
            nativeQuery = true)
    int voidByBooking(UUID bookingId);
}