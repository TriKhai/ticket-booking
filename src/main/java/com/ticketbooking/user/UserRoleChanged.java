package com.ticketbooking.user;

import java.util.UUID;

/**
 * Sự kiện (Spring application event) phát ra khi admin đổi role của một user.
 * Module auth lắng nghe để thu hồi phiên, nhờ vậy user không phải phụ thuộc ngược vào auth.
 */
public record UserRoleChanged(UUID userId, Role oldRole, Role newRole) {
    /** Mất bớt quyền: trước đó không phải CUSTOMER, giờ đổi sang role khác. */
    public boolean isDowngrade() {
        return oldRole != Role.CUSTOMER && newRole != oldRole;
    }
}
