package com.ticketbooking.admin;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** /api/v1/admin/** đã yêu cầu ROLE_ADMIN trong SecurityConfig. */
@RestController
class AdminStatsController {
    private final AdminStatsService service;

    AdminStatsController(AdminStatsService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/admin/stats")
    AdminStatsResponse stats() {
        return service.stats();
    }
}
