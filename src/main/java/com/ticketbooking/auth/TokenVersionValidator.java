package com.ticketbooking.auth;
import com.ticketbooking.common.security.AuthErrorCodes;
import com.ticketbooking.user.TokenState;
import com.ticketbooking.user.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Chạy sau khi chữ ký, hạn dùng và issuer đã hợp lệ: so claim "tv" với users.token_version.
 * Lệch → token này thuộc phiên cũ (đã đăng nhập nơi khác, bị đổi role, bị khoá) → 401.
 *
 * Cái giá: thêm 1 câu SELECT theo khoá chính cho mỗi request có token.
 * JWT không còn "stateless hoàn toàn"; đó là đánh đổi để thu hồi được token ngay lập tức.
 */
@Component
class TokenVersionValidator implements OAuth2TokenValidator<Jwt> {

    static final String CLAIM = "tv";

    private final UserRepository users;

    TokenVersionValidator(UserRepository users) {
        this.users = users;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        if (!(jwt.getClaims().get(CLAIM) instanceof Number tv)) {
            return invalid(OAuth2ErrorCodes.INVALID_TOKEN, "Token thiếu claim tv");          // token phát hành trước Task 2.6
        }
        Optional<TokenState> state;
        try {
            state = users.findTokenState(UUID.fromString(jwt.getSubject()));
        } catch (IllegalArgumentException e) {
            return invalid(OAuth2ErrorCodes.INVALID_TOKEN, "Subject không phải UUID");
        }
        if (state.isEmpty() || !state.get().enabled()) {
            return invalid(AuthErrorCodes.ACCOUNT_DISABLED, "Tài khoản không tồn tại hoặc đã bị khoá");
        }
        if (state.get().tokenVersion() != tv.intValue()) {
            return invalid(AuthErrorCodes.SESSION_REVOKED, "Phiên đăng nhập đã hết hiệu lực");
        }
        return OAuth2TokenValidatorResult.success();
    }

    /** errorCode riêng (AuthErrorCodes) để entry point trả đúng "code" cho FE: hết hạn hay bị đá ra. */
    private static OAuth2TokenValidatorResult invalid(String errorCode, String description) {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error(errorCode, description, null));
    }
}