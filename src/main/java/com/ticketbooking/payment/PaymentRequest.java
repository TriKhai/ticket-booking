package com.ticketbooking.payment;


import java.math.BigDecimal;
import java.time.Instant;

/** Dữ liệu để tạo link thanh toán – không phụ thuộc cổng nào (VNPay, MoMo...). */
record PaymentRequest(String txnRef, BigDecimal amount, Instant expiresAt, String orderInfo, String clientIp) {}