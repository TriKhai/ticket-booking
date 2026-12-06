package com.ticketbooking.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ticketbooking.auth.dto.LoginRequest;
import com.ticketbooking.auth.dto.RegisterRequest;
import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.common.security.JwtProperties;
import com.ticketbooking.user.Role;
import com.ticketbooking.user.User;
import com.ticketbooking.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Unit test thuần (không cần Docker) cho các quy tắc bảo mật của AuthService. */
class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private UserRepository users;
    private RefreshTokenRepository refreshTokens;
    private PasswordEncoder passwordEncoder;
    private TokenService tokenService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        refreshTokens = mock(RefreshTokenRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        tokenService = mock(TokenService.class);
        when(passwordEncoder.encode(anyString())).thenAnswer(inv -> "hashed:" + inv.getArgument(0));
        when(tokenService.createAccessToken(any())).thenReturn("access");
        when(tokenService.generateRefreshToken()).thenReturn("new-refresh");
        JwtProperties props = new JwtProperties("test", "unused", Duration.ofMinutes(15), Duration.ofDays(7));
        authService = new AuthService(users, refreshTokens, passwordEncoder, tokenService, props,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void register_alwaysCreatesCustomer_andNormalizesEmail() {
        authService.register(new RegisterRequest("  Alice@Example.COM ", "password123", "Alice"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(saved.getValue().getEmail()).isEqualTo("alice@example.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hashed:password123");
    }

    @Test
    void register_duplicateEmail_isConflict() {
        when(users.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("alice@example.com", "password123", "A")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).code())
                .isEqualTo(ErrorCode.EMAIL_ALREADY_USED);
    }

    @Test
    void login_unknownEmail_stillChecksPassword_andReturnsGenericError() {
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("ghost@example.com", "whatever")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).code())
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        verify(passwordEncoder).matches(any(), anyString()); // chống dò email bằng thời gian phản hồi
    }

    @Test
    void refresh_reusedToken_revokesAllSessionsOfUser() {
        UUID userId = UUID.randomUUID();
        RefreshToken used = new RefreshToken(userId, "h", NOW.minusSeconds(60), NOW.plus(Duration.ofDays(7)));
        used.revoke(NOW.minusSeconds(30));
        when(refreshTokens.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(used));

        assertThatThrownBy(() -> authService.refresh("stolen"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).code())
                .isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
        verify(refreshTokens).revokeAllForUser(userId, NOW);
        verify(tokenService, never()).createAccessToken(any());
    }

    @Test
    void refresh_expiredToken_isRejected() {
        RefreshToken expired = new RefreshToken(UUID.randomUUID(), "h", NOW.minus(Duration.ofDays(8)), NOW.minusSeconds(1));
        when(refreshTokens.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> authService.refresh("old"))
                .isInstanceOf(BusinessException.class);
        verify(tokenService, never()).createAccessToken(any());
    }
}
