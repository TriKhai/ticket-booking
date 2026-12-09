package com.ticketbooking.auth;

import com.ticketbooking.auth.dto.ChangePasswordRequest;
import com.ticketbooking.auth.dto.ForgotPasswordRequest;
import com.ticketbooking.auth.dto.ResetPasswordRequest;
import com.ticketbooking.auth.dto.TokenResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Mật khẩu: đổi (đã đăng nhập), quên & đặt lại (công khai – /api/v1/auth/** đã permitAll). */
@RestController
class AccountController {

    private final AuthService authService;
    private final PasswordResetService passwordReset;

    AccountController(AuthService authService, PasswordResetService passwordReset) {
        this.authService = authService;
        this.passwordReset = passwordReset;
    }

    /** Trả cặp token mới cho máy hiện tại; mọi máy khác bị đăng xuất. */
    @PutMapping("/api/v1/users/me/password")
    TokenResponse changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest req) {
        return authService.changePassword(UUID.fromString(jwt.getSubject()), req.currentPassword(), req.newPassword());
    }

    /** Luôn 204, kể cả email không tồn tại: không cho dò email đã đăng ký. */
    @PostMapping("/api/v1/auth/forgot-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forgotPassword(@Valid @RequestBody ForgotPasswordRequest req) {
        passwordReset.requestReset(req.email());
    }

    @PostMapping("/api/v1/auth/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        passwordReset.reset(req.token(), req.newPassword());
    }
}
