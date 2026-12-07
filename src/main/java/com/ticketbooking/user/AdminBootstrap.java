package com.ticketbooking.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tạo tài khoản ADMIN đầu tiên lúc khởi động, nếu có ADMIN_EMAIL và ADMIN_PASSWORD.
 * Chạy lại nhiều lần vẫn an toàn (idempotent): user đã tồn tại thì bỏ qua.
 */
@Component 
class AdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    AdminBootstrap(UserRepository users, PasswordEncoder passwordEncoder, @Value("${app.admin.email:}") String email, @Value("${app.admin.password:}") String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional 
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            log.info("Không có ADMIN_EMAIL/ADMIN_PASSWORD, bỏ qua tạo admin");
            return;
        }

        if (password.length() < 12) {
            throw new IllegalStateException("ADMIN_PASSWORD phải có ít nhất 12 ký tự");
        }

        String normalized = User.normalizeEmail(email);
        users.findByEmail(normalized).ifPresentOrElse(
            existing -> {
                if (existing.getRole() != Role.ADMIN) {
                    log.warn("User {} đã tồn tại với role {}, KHÔNG tự nâng lên ADMIN", normalized, existing.getRole());
                    }
            },
            () -> {
                users.save(User.newAdmin(normalized, passwordEncoder.encode(password), "Administrator"));
                log.info("Đã tạo tài khoản ADMIN {}", normalized);   // không bao giờ log mật khẩu
            }
        );
    }

    

}
