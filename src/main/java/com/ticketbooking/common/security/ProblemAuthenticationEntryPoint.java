package com.ticketbooking.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;

/**
 * 401 kèm body ProblemDetail + "code" để FE biết phải làm gì:
 * <ul>
 *   <li>TOKEN_EXPIRED – access token hết hạn → gọi /auth/refresh rồi gửi lại request.</li>
 *   <li>SESSION_REVOKED – đăng nhập ở máy khác / bị đổi quyền / đổi mật khẩu → refresh có thể cứu (đổi role)
 *       hoặc không (máy khác đăng nhập); refresh lỗi thì về màn đăng nhập.</li>
 *   <li>ACCOUNT_DISABLED – bị khoá → về màn đăng nhập, báo tài khoản bị khoá.</li>
 *   <li>INVALID_TOKEN – token hỏng/sai chữ ký; UNAUTHENTICATED – không gửi token.</li>
 * </ul>
 * Status và header WWW-Authenticate vẫn do BearerTokenAuthenticationEntryPoint của Spring đặt (chuẩn RFC 6750).
 */
class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final BearerTokenAuthenticationEntryPoint delegate = new BearerTokenAuthenticationEntryPoint();

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        delegate.commence(request, response, ex);
        Reason reason = classify(ex);
        ProblemJson.write(request, response, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized",
                reason.name(), reason.message);
    }

    enum Reason {
        UNAUTHENTICATED("Cần đăng nhập"),
        INVALID_TOKEN("Token không hợp lệ"),
        TOKEN_EXPIRED("Phiên đăng nhập đã hết hạn, vui lòng làm mới token"),
        SESSION_REVOKED("Phiên đăng nhập đã bị thay thế hoặc thu hồi, vui lòng đăng nhập lại"),
        ACCOUNT_DISABLED("Tài khoản đã bị khoá");

        final String message;

        Reason(String message) {
            this.message = message;
        }
    }

    /**
     * Lỗi kiểm tra JWT nằm trong chuỗi cause: InvalidBearerTokenException → JwtValidationException(errors).
     * Một token có thể dính nhiều lỗi cùng lúc (vừa hết hạn vừa bị thu hồi): ưu tiên lỗi mà refresh KHÔNG cứu được.
     */
    static Reason classify(AuthenticationException ex) {
        JwtValidationException validation = findCause(ex, JwtValidationException.class);
        if (validation == null) {
            return ex instanceof org.springframework.security.oauth2.server.resource.InvalidBearerTokenException
                    ? Reason.INVALID_TOKEN : Reason.UNAUTHENTICATED;
        }
        Collection<OAuth2Error> errors = validation.getErrors();
        Set<String> codes = errors.stream().map(OAuth2Error::getErrorCode).collect(Collectors.toSet());
        if (codes.contains(AuthErrorCodes.ACCOUNT_DISABLED)) return Reason.ACCOUNT_DISABLED;
        if (codes.contains(AuthErrorCodes.SESSION_REVOKED)) return Reason.SESSION_REVOKED;
        boolean expired = errors.stream().anyMatch(e -> e.getDescription() != null
                && e.getDescription().startsWith("Jwt expired"));      // mô tả cố định của JwtTimestampValidator
        return expired ? Reason.TOKEN_EXPIRED : Reason.INVALID_TOKEN;
    }

    private static <T extends Throwable> T findCause(Throwable ex, Class<T> type) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return type.cast(t);
            }
        }
        return null;
    }
}
