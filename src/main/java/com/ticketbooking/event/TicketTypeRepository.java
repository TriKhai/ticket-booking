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

    /** Đổi tên hạng vé: trùng với hạng KHÁC trong cùng event mới là lỗi (trùng với chính nó thì được). */
    boolean existsByEventIdAndNameIgnoreCaseAndIdNot(UUID eventId, String name, UUID id);

    /** Xoá event DRAFT: xoá hết hạng vé của nó trong 1 câu SQL (bảng ticket_types không có ON DELETE CASCADE). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from TicketType t where t.eventId = :eventId")
    int deleteAllOfEvent(UUID eventId);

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

    
    // --- Đặt Vé
    /** Trừ vé: kiểm tra và trừ là MỘT câu SQL. 1 = thành công, 0 = không đủ vé. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE ticket_types
            SET available_quantity = available_quantity - :qty, version = version + 1
            WHERE id = :id AND available_quantity >= :qty
            """, nativeQuery = true)
    int tryReserve(UUID id, int qty);

    /** Nhả vé. Điều kiện chặn cộng vượt total (phòng bug nhả 2 lần). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE ticket_types
            SET available_quantity = available_quantity + :qty, version = version + 1
            WHERE id = :id AND available_quantity + :qty <= total_quantity
            """, nativeQuery = true)
    int release(UUID id, int qty);
}