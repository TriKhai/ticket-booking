package com.ticketbooking.booking;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface BookingRepository extends JpaRepository<Booking, UUID> {

    Optional<Booking> findByUserIdAndIdempotencyKey(UUID userId, String key);

    /** Chủ booking mới thấy; người khác → empty → 404 (chống IDOR như Mốc 2). */
    @EntityGraph(attributePaths = "items")
    Optional<Booking> findByIdAndUserId(UUID id, UUID userId);

    /** Danh sách KHÔNG kèm items – xem bẫy "phân trang + fetch collection" bên dưới. */
    Page<Booking> findByUserId(UUID userId, Pageable pageable);

    /** Tổng vé user đang giữ/đã mua của 1 event (giới hạn vé/user). */
    @Query("""
            select coalesce(sum(i.quantity), 0) from BookingItem i
            where i.booking.userId = :userId and i.booking.eventId = :eventId
              and i.booking.status in (com.ticketbooking.booking.BookingStatus.HELD,
                                       com.ticketbooking.booking.BookingStatus.PAID)""")
    int countActiveTickets(UUID userId, UUID eventId);

    /** Task 3.4: lấy 1 lô booking hết hạn, khoá dòng, BỎ QUA dòng job khác đang giữ. */
    @Query(value = """
            SELECT id FROM bookings
             WHERE status = 'HELD' AND hold_expires_at < :now
             ORDER BY hold_expires_at
             LIMIT :limit
             FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<UUID> lockExpiredBatch(Instant now, int limit);

    /** Đổi trạng thái CHỈ KHI đang HELD. Trả 1 = mình thắng, 0 = bên khác đã đổi trước. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE bookings
               SET status = :newStatus, updated_at = :now, version = version + 1
             WHERE id = :id AND status = 'HELD'""", nativeQuery = true)
    int transitionFromHeld(UUID id, String newStatus, Instant now);

    @Query("select new com.ticketbooking.booking.ItemQty(i.id.ticketTypeId, i.quantity) "
     + "from BookingItem i where i.id.bookingId = :bookingId")
    List<ItemQty> findItemQuantities(UUID bookingId);
}