package com.ticketbooking.event;


import com.ticketbooking.common.web.PageResponse;
import com.ticketbooking.event.dto.EventSummary;
import com.ticketbooking.event.dto.PublicEventDetail;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/v1/events/** đã permitAll trong SecurityConfig: không cần đăng nhập. */
@RestController
@RequestMapping("/api/v1/events")
class PublicEventController {

    private final PublicEventService service;
    private final EventSearchCriteriaConverter converter;

    PublicEventController(PublicEventService service, EventSearchCriteriaConverter converter) {
        this.service = service;
        this.converter = converter;
    }

    /**
     * Ví dụ: /api/v1/events?q=rock&city=Hà Nội&categoryCodes=CONCERT,FESTIVAL&priceTo=1000000&onlyAvailable=true
     *        &page=0&size=20&sort=startsAt,asc
     */
    @GetMapping
    PageResponse<EventSummary> search(@RequestParam Map<String, String> params,
                                      @RequestParam(required = false) List<String> categoryCodes,
                                      Pageable pageable) {
        return service.search(converter.toCriteria(params, categoryCodes), pageable);
    }

    @GetMapping("/{id}")
    PublicEventDetail detail(@PathVariable UUID id) {
        return service.detail(id);
    }
}