package com.ticketbooking.event;


import com.ticketbooking.common.util.LikePatterns;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Tên class PHẢI là tên interface repository + "Impl" (EventRepository → EventRepositoryImpl),
 * Spring Data mới tự tìm thấy và ghép vào.
 *
 * Quy tắc an toàn: GIÁ TRỊ từ client luôn đi qua tham số bind (:ten), không bao giờ nối vào chuỗi SQL.
 * Thứ duy nhất được nối là các đoạn SQL cố định do mình viết, và tên cột lấy từ whitelist EventSorts.
 */
class EventRepositoryImpl implements EventRepositoryCustom {

    @PersistenceContext
    private EntityManager em;

    @Override
    public Page<UUID> searchIdsNative(EventSearchCriteria c, Pageable pageable) {
        Map<String, Object> params = new HashMap<>();
        StringBuilder from = new StringBuilder();
        joinClause(c, from);
        from.append(" WHERE e.status = 'PUBLISHED'");
        whereSimple(c, from, params);
        whereSpecial(c, from, params);

        Query countQuery = em.createNativeQuery("SELECT count(*) " + from);
        params.forEach(countQuery::setParameter);
        long total = ((Number) countQuery.getSingleResult()).longValue();

        Query pageQuery = em.createNativeQuery(
                "SELECT e.id " + from + orderBy(EventSorts.validated(pageable.getSort())) + " LIMIT :limit OFFSET :offset");
        params.forEach(pageQuery::setParameter);
        pageQuery.setParameter("limit", pageable.getPageSize());
        pageQuery.setParameter("offset", pageable.getOffset());
        @SuppressWarnings("unchecked")
        List<UUID> ids = pageQuery.getResultList();
        return new PageImpl<>(ids, pageable, total);
    }

    private static void joinClause(EventSearchCriteria c, StringBuilder sql) {
        sql.append("FROM events e");
        if (c.city() != null) {
            sql.append(" JOIN venues v ON v.id = e.venue_id");
        }
    }

    /** Các điều kiện so sánh trực tiếp trên cột của events / venues. */
    private static void whereSimple(EventSearchCriteria c, StringBuilder sql, Map<String, Object> params) {
        if (c.q() != null) {
            sql.append(" AND e.title ILIKE :q");                // \ là ký tự escape mặc định của LIKE trong Postgres
            params.put("q", LikePatterns.contains(c.q()));
        }
        if (c.city() != null) {
            sql.append(" AND lower(v.city) = :city");
            params.put("city", c.city().toLowerCase(Locale.ROOT));
        }
        if (c.venueId() != null) {
            sql.append(" AND e.venue_id = :venueId");
            params.put("venueId", c.venueId());
        }
        if (c.organizerId() != null) {
            sql.append(" AND e.organizer_id = :organizerId");
            params.put("organizerId", c.organizerId());
        }
        if (c.from() != null) {
            sql.append(" AND e.starts_at >= :from");
            params.put("from", c.from());
        }
        if (c.to() != null) {
            sql.append(" AND e.starts_at < :to");
            params.put("to", c.to());
        }
    }

    /** Các điều kiện trên bảng con: dùng EXISTS thay vì JOIN để không nhân bản dòng event. */
    private static void whereSpecial(EventSearchCriteria c, StringBuilder sql, Map<String, Object> params) {
        if (!c.categoryCodes().isEmpty()) {
            // Text block tự cắt khoảng trắng đầu dòng, nên dấu cách trước AND phải nằm NGOÀI text block
            sql.append(" ").append("""
                    AND EXISTS (SELECT 1 FROM event_categories ec
                                JOIN categories cat ON cat.id = ec.category_id
                                WHERE ec.event_id = e.id AND cat.code IN (:codes))""");
            params.put("codes", c.categoryCodes());
        }
        if (c.hasTicketTypeFilter()) {
            sql.append(" AND EXISTS (SELECT 1 FROM ticket_types tt WHERE tt.event_id = e.id");
            if (c.priceFrom() != null) {
                sql.append(" AND tt.price >= :priceFrom");
                params.put("priceFrom", c.priceFrom());
            }
            if (c.priceTo() != null) {
                sql.append(" AND tt.price <= :priceTo");
                params.put("priceTo", c.priceTo());
            }
            if (c.onlyAvailable()) {
                sql.append(" AND tt.available_quantity > 0");
            }
            sql.append(")");
        }
    }

    private static String orderBy(Sort sort) {
        StringBuilder sql = new StringBuilder(" ORDER BY ");
        for (Sort.Order order : sort) {
            sql.append(EventSorts.ALLOWED.get(order.getProperty()))   // tên cột lấy từ whitelist
                    .append(order.isAscending() ? " ASC" : " DESC")
                    .append(", ");
        }
        return sql.append("e.id").toString();                        // thêm id để thứ tự luôn ổn định giữa các trang
    }
}