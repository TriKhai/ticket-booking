package com.ticketbooking.user;

import java.time.Instant;
import java.util.UUID;

/** DTO trả về thông tin user. Không bao giờ trả entity User (có passwordHash) ra ngoài. */
record UserResponse (UUID id, String email, String fullName, Role role, Instant createAt) {
    static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.getCreatedAt());
    }
}
