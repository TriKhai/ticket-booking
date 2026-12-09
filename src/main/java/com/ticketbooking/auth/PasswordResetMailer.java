package com.ticketbooking.auth;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Gửi mail đặt lại mật khẩu sau khi transaction commit. Gửi lỗi chỉ log (không làm hỏng request:
 * API forgot-password luôn trả 204 dù email có tồn tại hay không).
 * TODO Task 5.3: chuyển sang Transactional Outbox để gửi lại được khi SMTP lỗi.
 */
@Component
class PasswordResetMailer {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailer.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final String frontendUrl;
    private final Duration ttl;

    PasswordResetMailer(JavaMailSender mailSender,
                        @Value("${app.mail.from:no-reply@ticketbooking.local}") String from,
                        @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl,
                        @Value("${app.auth.password-reset-ttl:30m}") Duration ttl) {
        this.mailSender = mailSender;
        this.from = from;
        this.frontendUrl = frontendUrl;
        this.ttl = ttl;
    }

    @TransactionalEventListener
    void send(PasswordResetRequested event) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(event.email());
        message.setSubject("Đặt lại mật khẩu Ticket Booking");
        message.setText("""
                Xin chào %s,

                Bạn (hoặc ai đó) vừa yêu cầu đặt lại mật khẩu. Mở link sau trong %d phút:
                %s/reset-password?token=%s

                Nếu không phải bạn, hãy bỏ qua email này – mật khẩu của bạn không thay đổi.
                """.formatted(event.fullName(), ttl.toMinutes(), frontendUrl, event.rawToken()));
        try {
            mailSender.send(message);
        } catch (MailException e) {
            log.warn("Không gửi được mail đặt lại mật khẩu: {}", e.getMessage());   // KHÔNG log token
        }
    }
}
