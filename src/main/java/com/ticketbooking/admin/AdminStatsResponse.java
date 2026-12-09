package com.ticketbooking.admin;

import java.util.Map;

/**
 * @param usersByRole   số user theo role, đủ mọi role (role chưa có ai = 0)
 * @param eventsByStatus số sự kiện theo trạng thái, đủ mọi trạng thái
 * @param tickets        vé của các sự kiện đang PUBLISHED
 */
record AdminStatsResponse(Map<String, Long> usersByRole, long disabledUsers,
                          Map<String, Long> eventsByStatus, TicketStats tickets) {

    /** taken = total - available = vé đang được giữ chỗ (HELD) + đã bán (PAID). Tách riêng sau Mốc 3-4. */
    record TicketStats(long total, long available, long taken) {
    }
}
