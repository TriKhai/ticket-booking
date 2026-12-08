package com.ticketbooking.event;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface TicketTypeRepository extends JpaRepository<TicketType, UUID> {

    List<TicketType> findByEventIdOrderByPriceAsc(UUID eventId);

    int countByEventId(UUID eventId);

    boolean existsByEventIdAndNameIgnoreCase(UUID eventId, String name);

    /**
     * Tăng/giảm tổng vé ngay cả khi đang bán. Điều kiện nằm trong WHERE nên kiểm tra và cập nhật
     * là MỘT thao tác nguyên tử: không thể giảm xuống dưới số vé đã bán. Trả 0 dòng = không hợp lệ.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE ticket_types
               SET total_quantity     = total_quantity + :delta,
                   available_quantity = available_quantity + :delta,
                   version            = version + 1
             WHERE id = :id
               AND available_quantity + :delta >= 0
               AND total_quantity + :delta > 0
            """, nativeQuery = true)
    int adjustQuantity(UUID id, int delta);

    /** Lấy hạng vé của cả trang event trong 1 câu SQL (WHERE event_id IN (...)), rồi gom nhóm trong Java. */
    List<TicketType> findByEventIdIn(Collection<UUID> eventIds);
}