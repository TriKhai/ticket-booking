package com.ticketbooking.payment;


import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;

/** app.payment.vnpay.* – tmn-code và hash-secret lấy từ tài khoản sandbox, đưa vào .env, KHÔNG commit. */
@Validated
@ConfigurationProperties(prefix = "app.payment.vnpay")
record VnpayProperties(
        @NotBlank String tmnCode,
        @NotBlank String hashSecret,
        @NotBlank String payUrl,
        @NotBlank String returnUrl) {
}
