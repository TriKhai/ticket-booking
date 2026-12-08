package com.ticketbooking.event;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Phần repository tự viết. Spring Data ghép class EventRepositoryImpl vào EventRepository. */
interface EventRepositoryCustom {

    /** Phiên bản (a): native SQL dựng bằng StringBuilder, trả về id theo đúng thứ tự trang. */
    Page<UUID> searchIdsNative(EventSearchCriteria criteria, Pageable pageable);
}