package com.ticketbooking.common.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Inject Clock thay vì gọi Instant.now() trực tiếp để test được logic hết hạn (giữ chỗ, token). */
@Configuration(proxyBeanMethods = false)
class ClockConfig {

    /**
     * Làm tròn xuống micro giây: Postgres TIMESTAMPTZ chỉ lưu tới micro giây, còn Instant của Java tới nano giây.
     * Không làm tròn thì giá trị trả về lúc tạo (...768017095Z) khác giá trị đọc lại từ DB (...768017Z).
     */
    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }
}