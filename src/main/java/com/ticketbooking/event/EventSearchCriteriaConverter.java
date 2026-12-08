package com.ticketbooking.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ticketbooking.common.util.MapUtil;

/** Query string (Map) → EventSearchCriteria. Mọi chỗ "rỗng = không lọc" được xử lý tại đây. */
@Component 
class EventSearchCriteriaConverter {
    EventSearchCriteria toCriteria(Map<String, String> params, List<String> categoryCodes) {
        List<String> codes = categoryCodes == null ? List.of() : categoryCodes.stream()
                .filter(c -> c != null && !c.isBlank())
                .map(c -> c.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
        return EventSearchCriteria.builder()
                .q(MapUtil.getObject(params, "q", String.class))
                .city(MapUtil.getObject(params, "city", String.class))
                .venueId(MapUtil.getObject(params, "venueId", UUID.class))
                .categoryCodes(codes)
                .from(MapUtil.getObject(params, "from", Instant.class))
                .to(MapUtil.getObject(params, "to", Instant.class))
                .priceFrom(MapUtil.getObject(params, "priceFrom", BigDecimal.class))
                .priceTo(MapUtil.getObject(params, "priceTo", BigDecimal.class))
                .onlyAvailable(Boolean.TRUE.equals(MapUtil.getObject(params, "onlyAvailable", Boolean.class)))
                .organizerId(MapUtil.getObject(params, "organizerId", UUID.class))
                .build();
    }     
}
