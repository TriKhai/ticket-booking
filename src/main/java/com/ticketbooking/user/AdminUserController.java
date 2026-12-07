package com.ticketbooking.user;

import java.util.UUID;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/** Đã được SecurityConfig chặn: mọi đường dẫn /api/v1/admin/** cần ROLE_ADMIN. */
@RestController 
@RequestMapping("/api/v1/admin/users")
class AdminUserController {
    private final UserAdminService service;
    
    AdminUserController(UserAdminService service) {
        this.service = service;
    }

    @PutMapping("/{id}/role")
    UserResponse changeRole(@PathVariable UUID id, @Valid @RequestBody ChangeRoleRequest req) {
        return service.changeRole(id, req.role());
    }
}
