package com.ticketbooking.admin;

import com.ticketbooking.event.EventStatus;
import com.ticketbooking.user.Role;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AdminStatsService {
    private final JdbcTemplate jdbc;

    AdminStatsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** readOnly: các câu SELECT dưới đây đọc trên cùng 1 transaction → các con số nhất quán với nhau hơn. */
    @Transactional(readOnly = true)
    AdminStatsResponse stats() {
        Map<String, Long> usersByRole = zeroed(Role.values());
        jdbc.query("SELECT role, count(*) FROM users GROUP BY role",
                rs -> { usersByRole.put(rs.getString(1), rs.getLong(2)); });
        long disabled = jdbc.queryForObject("SELECT count(*) FROM users WHERE NOT enabled", Long.class);

        Map<String, Long> eventsByStatus = zeroed(EventStatus.values());
        jdbc.query("SELECT status, count(*) FROM events GROUP BY status",
                rs -> { eventsByStatus.put(rs.getString(1), rs.getLong(2)); });

        AdminStatsResponse.TicketStats tickets = jdbc.queryForObject("""
                SELECT coalesce(sum(t.total_quantity), 0), coalesce(sum(t.available_quantity), 0)
                  FROM ticket_types t JOIN events e ON e.id = t.event_id
                 WHERE e.status = 'PUBLISHED'""",
                (rs, i) -> new AdminStatsResponse.TicketStats(rs.getLong(1), rs.getLong(2), rs.getLong(1) - rs.getLong(2)));
        return new AdminStatsResponse(usersByRole, disabled, eventsByStatus, tickets);
    }

    private static Map<String, Long> zeroed(Enum<?>[] values) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (Enum<?> v : values) map.put(v.name(), 0L);
        return map;
    }
}
