package com.ticketbooking.payment;

import java.util.Map;

/**
 * Kết quả đọc + kiểm chữ ký callback từ cổng thanh toán.
 * amountTimes100: VNPay gửi số tiền × 100 (100.000đ → "10000000").
 */
record VerifiedCallback(
        boolean signatureValid,
        String txnRef,
        long amountTimes100,
        String transactionNo,
        boolean success,
        String responseCode,
        Map<String, String> raw) {
}