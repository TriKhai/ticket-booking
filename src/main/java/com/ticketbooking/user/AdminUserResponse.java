package com.ticketbooking.user;

import java.time.Instant;
import java.util.UUID;

/** Bản dành cho admin: thêm trạng thái khoá. UserResponse (cho /users/me) giữ nguyên để không vỡ FE. */
record AdminUserResponse(UUID id, String email, String fullName, Role role, boolean enabled, Instant createdAt) {
    static AdminUserResponse from(User u) {
        return new AdminUserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.isEnabled(),
                u.getCreatedAt());
    }
}
