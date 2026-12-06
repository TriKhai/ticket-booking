package com.ticketbooking.support;

import java.time.Instant;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Import vào integration test nào cần tua thời gian: @Import(MutableClockConfig.class). */
@TestConfiguration(proxyBeanMethods = false)
public class MutableClockConfig {
    @Bean
    @Primary
    MutableClock mutableClock() {
        // Bắt đầu từ giờ THẬT, không dùng ngày cố định: xem bẫy 1.
        return new MutableClock(Instant.now());
    }
}
