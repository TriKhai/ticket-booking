package com.ticketbooking.auth;

import com.ticketbooking.user.UserEnabledChanged;
import com.ticketbooking.user.UserRepository;
import com.ticketbooking.user.UserRoleChanged;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Đổi role bất kỳ → tăng token version: access token cũ (mang role cũ) bị từ chối NGAY, không đợi 15 phút.
 * Client gọi refresh để lấy token mang role mới. Riêng khi bị hạ quyền thì thu hồi luôn refresh token:
 * user phải đăng nhập lại.
 */
@Component
class SessionRevocationListener {

    private static final Logger log = LoggerFactory.getLogger(SessionRevocationListener.class);

    private final RefreshTokenRepository refreshTokens;
    private final UserRepository users;
    private final Clock clock;

    SessionRevocationListener(RefreshTokenRepository refreshTokens, UserRepository users, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.clock = clock;
    }

    @EventListener
    void onRoleChanged(UserRoleChanged event) {
        users.incrementTokenVersion(event.userId());
        if (event.isDowngrade()) {
            int revoked = refreshTokens.revokeAllForUser(event.userId(), clock.instant(), RevokeReason.ROLE_CHANGED);
            log.info("User {} bị đổi role {} -> {}, thu hồi {} phiên", event.userId(), event.oldRole(), event.newRole(), revoked);
        }
    }

    /** Bị khoá → đá NGAY: access token đang dùng bị từ chối (tv lệch + enabled = false), refresh bị thu hồi. */
    @EventListener
    void onEnabledChanged(UserEnabledChanged event) {
        if (!event.enabled()) {
            users.incrementTokenVersion(event.userId());
            int revoked = refreshTokens.revokeAllForUser(event.userId(), clock.instant(), RevokeReason.ACCOUNT_DISABLED);
            log.info("User {} bị khoá, thu hồi {} phiên", event.userId(), revoked);
        }
    }
}
