package com.ticketbooking.auth;

import com.ticketbooking.auth.dto.LoginRequest;
import com.ticketbooking.auth.dto.RegisterRequest;
import com.ticketbooking.auth.dto.TokenResponse;
import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.common.security.JwtProperties;
import com.ticketbooking.user.User;
import com.ticketbooking.user.UserRepository;
import java.util.UUID;
import java.time.Clock; 
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final JwtProperties props;
    private final Clock clock; // dependency lấy giờ hiện tại, thay vì gọi Instant,now() làm vậy khi viết test tua được thời gian
    private final boolean singleSession;
    /** Hash giả để so khi email không tồn tại → thời gian phản hồi như nhau, tránh dò email bằng timing. */
    private final String dummyHash; // dependency tạo sẵn một bcrypt hash giả một lần ngay lúc khởi động

    AuthService(UserRepository users, RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder,
                TokenService tokenService, JwtProperties props, Clock clock,
                @Value("${app.auth.single-session:true}") boolean singleSession) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.props = props;
        this.clock = clock;
        this.singleSession = singleSession;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Transactional
    public TokenResponse register(RegisterRequest req) {
        String email = User.normalizeEmail(req.email());
        if (users.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_USED);
        }
        
        User user = User.newCustomer(email, passwordEncoder.encode(req.password()), req.fullName().trim());
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) { // 2 request đăng ký cùng email chạy song song
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_USED);
        }
        return issueTokens(user);
    }

    @Transactional
    public TokenResponse login(LoginRequest req) {
        User user = users.findByEmail(User.normalizeEmail(req.email())).orElse(null);
        String hash = user != null ? user.getPasswordHash() : dummyHash;
        boolean passwordOk = passwordEncoder.matches(req.password(), hash);
        if (user == null || !passwordOk || !user.isEnabled()) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS); // cùng 1 thông báo cho mọi trường hợp
        }
        if (singleSession) {
            // Đá mọi phiên cũ: access token cũ lệch tv → 401, refresh token cũ bị thu hồi
            users.incrementTokenVersion(user.getId());
            refreshTokens.revokeAllForUser(user.getId(), clock.instant(), RevokeReason.SESSION_REPLACED);
        }
        return issueTokens(user);
    }

    /**
     * Refresh token xoay vòng: mỗi token chỉ dùng được 1 lần.
     * Nếu token đã bị thu hồi mà vẫn được gửi lên → có thể đã bị đánh cắp → thu hồi toàn bộ phiên của user.
     * noRollbackFor: việc thu hồi phải được commit dù sau đó ném lỗi 401.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse refresh(String rawRefreshToken) {
        Instant now = clock.instant();
        RefreshToken token = refreshTokens.findByTokenHashForUpdate(TokenService.hash(rawRefreshToken))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));

        if (token.isRevoked()) {
            // Chỉ token ĐÃ XOAY VÒNG bị dùng lại mới là đánh cắp. Token bị thu hồi vì đăng nhập nơi khác
            // mà cũng xử như đánh cắp thì máy cũ chỉ cần gọi refresh là đá luôn phiên mới.
            if (token.wasRotated()) {
                int revoked = refreshTokens.revokeAllForUser(token.getUserId(), now, RevokeReason.REUSE_DETECTED);
                log.warn("Refresh token reuse detected for user {} – revoked {} active sessions", token.getUserId(), revoked);
            }
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        if (token.isExpired(now)) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        User user = users.findById(token.getUserId())
                .filter(User::isEnabled)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));
        token.revoke(now, RevokeReason.ROTATED);
        return issueTokens(user);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokens.findByTokenHash(TokenService.hash(rawRefreshToken))
                .ifPresent(t -> t.revoke(clock.instant(), RevokeReason.LOGOUT));
    }

    /**
     * Đổi mật khẩu khi đang đăng nhập. Mọi máy khác bị đá ra (tăng tv + thu hồi refresh token),
     * máy hiện tại nhận cặp token MỚI trong response nên không phải đăng nhập lại.
     */
    @Transactional
    public TokenResponse changePassword(UUID userId, String currentPassword, String newPassword) {
        User user = users.findById(userId)
                .filter(User::isEnabled)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.WRONG_PASSWORD);
        }
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        users.incrementTokenVersion(userId);
        refreshTokens.revokeAllForUser(userId, clock.instant(), RevokeReason.PASSWORD_CHANGED);
        return issueTokens(user);
    }

    private TokenResponse issueTokens(User user) {
        Instant now = clock.instant();
        String refresh = tokenService.generateRefreshToken();
        refreshTokens.save(new RefreshToken(user.getId(), TokenService.hash(refresh), now, now.plus(props.refreshTokenTtl())));
        int tokenVersion = users.findTokenVersion(user.getId());     // luôn đọc từ DB, không tin giá trị trong entity
        return new TokenResponse(tokenService.createAccessToken(user, tokenVersion), refresh, "Bearer",
                props.accessTokenTtl().toSeconds());
    }
}