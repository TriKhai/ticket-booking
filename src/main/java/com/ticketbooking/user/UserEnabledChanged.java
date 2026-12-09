package com.ticketbooking.user;

import java.util.UUID;

/**
 * Phát ra khi admin khoá / mở khoá tài khoản. Module auth lắng nghe để đá mọi phiên của user bị khoá,
 * giống cách nó xử lý UserRoleChanged – user không phụ thuộc ngược vào auth.
 */
public record UserEnabledChanged(UUID userId, boolean enabled) {
}
