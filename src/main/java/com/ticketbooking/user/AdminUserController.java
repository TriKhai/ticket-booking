package com.ticketbooking.user;

import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ticketbooking.common.web.PageResponse;

import jakarta.validation.Valid;

/** Đã được SecurityConfig chặn: mọi đường dẫn /api/v1/admin/** cần ROLE_ADMIN. */
@RestController 
@RequestMapping("/api/v1/admin/users")
class AdminUserController {
    private final UserAdminService service;
    
    AdminUserController(UserAdminService service) {
        this.service = service;
    }

    /** GET /admin/users?q=&role=&enabled=&page=&size= – q tìm trong email và họ tên. */
    @GetMapping
    PageResponse<AdminUserResponse> search(@RequestParam(required = false) String q,
                                           @RequestParam(required = false) Role role,
                                           @RequestParam(required = false) Boolean enabled,
                                           @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
                                           Pageable pageable) {
        return service.search(q, role, enabled, pageable);
    }

    @PutMapping("/{id}/role")
    UserResponse changeRole(@PathVariable UUID id, @Valid @RequestBody ChangeRoleRequest req) {
        return service.changeRole(id, req.role());
    }

    @PutMapping("/{id}/enabled")
    AdminUserResponse setEnabled(@PathVariable UUID id, @Valid @RequestBody EnabledRequest req) {
        return service.setEnabled(id, req.enabled());
    }
}
