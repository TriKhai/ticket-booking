package com.ticketbooking.auth;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.user.User;
import com.ticketbooking.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quên mật khẩu → mail link (token 1 lần, 30 phút) → đặt mật khẩu mới → đá mọi phiên cũ. */
@Service
class PasswordResetService {

    private final UserRepository users;
    private final PasswordResetTokenRepository resetTokens;
    private final RefreshTokenRepository refreshTokens;
    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final Duration ttl;

    PasswordResetService(UserRepository users, PasswordResetTokenRepository resetTokens,
                         RefreshTokenRepository refreshTokens, TokenService tokenService,
                         PasswordEncoder passwordEncoder, ApplicationEventPublisher events, Clock clock,
                         @Value("${app.auth.password-reset-ttl:30m}") Duration ttl) {
        this.users = users;
        this.resetTokens = resetTokens;
        this.refreshTokens = refreshTokens;
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
        this.clock = clock;
        this.ttl = ttl;
    }

    /**
     * Không báo email có tồn tại hay không (controller luôn trả 204) → không dò được email nào đã đăng ký.
     * Token gốc chỉ nằm trong mail; DB lưu hash.
     */
    @Transactional
    void requestReset(String email) {
        users.findByEmail(User.normalizeEmail(email)).filter(User::isEnabled).ifPresent(user -> {
            Instant now = clock.instant();
            resetTokens.deleteUnusedForUser(user.getId());
            String raw = tokenService.generateRefreshToken();        // 256 bit ngẫu nhiên, an toàn cho URL
            resetTokens.save(new PasswordResetToken(user.getId(), TokenService.hash(raw), now, now.plus(ttl)));
            events.publishEvent(new PasswordResetRequested(user.getEmail(), user.getFullName(), raw));
        });
    }

    @Transactional
    void reset(String rawToken, String newPassword) {
        Instant now = clock.instant();
        PasswordResetToken token = resetTokens.findByTokenHashForUpdate(TokenService.hash(rawToken))
                .filter(t -> t.isUsable(now))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RESET_TOKEN));
        User user = users.findById(token.getUserId())
                .filter(User::isEnabled)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RESET_TOKEN));
        token.markUsed(now);
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        // Ai đang giữ phiên cũ (có thể chính kẻ đã đoán được mật khẩu) bị đá ra ngay
        users.incrementTokenVersion(user.getId());
        refreshTokens.revokeAllForUser(user.getId(), now, RevokeReason.PASSWORD_CHANGED);
    }
}
