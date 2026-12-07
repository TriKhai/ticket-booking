package com.ticketbooking.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminBootstrapTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);

    @Test
    void noEnv_doesNothing() {
        new AdminBootstrap(users, encoder, "", "").run(null);
        verify(users, never()).save(any());
    }

    @Test
    void createsAdmin_whenMissing() {
        when(users.findByEmail("admin@x.com")).thenReturn(Optional.empty());
        when(encoder.encode("a-very-long-password")).thenReturn("hashed");

        new AdminBootstrap(users, encoder, " Admin@X.com ", "a-very-long-password").run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
        assertThat(saved.getValue().getEmail()).isEqualTo("admin@x.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hashed");
    }

    @Test
    void existingUser_isNotTouched() {
        when(users.findByEmail("admin@x.com"))
                .thenReturn(Optional.of(User.newCustomer("admin@x.com", "h", "Someone")));

        new AdminBootstrap(users, encoder, "admin@x.com", "a-very-long-password").run(null);

        verify(users, never()).save(any());
    }

    @Test
    void shortPassword_failsFast() {
        assertThatThrownBy(() -> new AdminBootstrap(users, encoder, "admin@x.com", "short").run(null))
                .isInstanceOf(IllegalStateException.class);
    }
}