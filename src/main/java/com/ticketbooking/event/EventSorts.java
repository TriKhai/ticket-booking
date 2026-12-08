package com.ticketbooking.event;

import java.util.Map;

import org.springframework.data.domain.Sort;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;

/**
 * Whitelist các trường được phép sắp xếp. Tên trường từ client KHÔNG BAO GIỜ được nối thẳng vào SQL.
 * Map: tên thuộc tính Java (dùng cho Specification) → tên cột SQL (dùng cho native query).
 */
final class EventSorts {
    static final Map<String, String> ALLOWED = Map.of(
            "startsAt", "e.starts_at",
            "createdAt", "e.created_at",
            "title", "e.title");

    private EventSorts() {
    }

    static Sort validated(Sort requested) {
        if (requested.isUnsorted()) {
            return Sort.by("startsAt");
        }
        for (Sort.Order order: requested) {
            if (!ALLOWED.containsKey(order.getProperty())) {
                throw new BusinessException(ErrorCode.INVALID_PARAMETER, "Chỉ được sắp xếp theo: " + String.join(", ", ALLOWED.keySet()));
            }
        }
        return requested;
    }
}
