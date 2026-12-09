package com.ticketbooking.common.security;

/**
 * Mã lỗi nội bộ mà validator gắn vào OAuth2Error, để ProblemAuthenticationEntryPoint biết VÌ SAO token bị từ chối.
 * Không phải mã gửi ra header WWW-Authenticate (header vẫn là "invalid_token" theo RFC 6750).
 * Đặt ở common để auth (nơi ghi) và common.security (nơi đọc) dùng chung mà không phụ thuộc vòng.
 */
public final class AuthErrorCodes {

    /** token_version trong DB đã đổi: đăng nhập nơi khác, đổi role, đổi mật khẩu. */
    public static final String SESSION_REVOKED = "session_revoked";

    /** Tài khoản bị khoá hoặc không còn tồn tại. */
    public static final String ACCOUNT_DISABLED = "account_disabled";

    private AuthErrorCodes() {
    }
}
