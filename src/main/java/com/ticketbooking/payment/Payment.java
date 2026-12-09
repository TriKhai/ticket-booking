package com.ticketbooking.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Mỗi lần cổng thanh toán báo kết quả = 1 dòng. UNIQUE(provider, provider_txn_id) chống ghi trùng. */
@Entity
@Table(name = "payments")
class Payment {
    @Id
    private UUID id;

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(nullable = false, length = 20, updatable = false)
    private String provider;

    @Column(name = "provider_txn_id", nullable = false, length = 100, updatable = false)
    private String providerTxnId;

    @Column(nullable = false, precision = 12, scale = 0, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    /** Lưu nguyên văn tham số VNPay gửi (JSONB) – để đối soát / tra cứu khi có tranh chấp. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload", nullable = false, columnDefinition = "jsonb", updatable = false)
    private Map<String, String> rawPayload;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Payment() {}

    Payment(UUID bookingId, String provider, String providerTxnId, BigDecimal amount, PaymentStatus status,
            Map<String, String> rawPayload, Instant now) {
        this.id = UUID.randomUUID();
        this.bookingId = bookingId;
        this.provider = provider;
        this.providerTxnId = providerTxnId;
        this.amount = amount;
        this.status = status;
        this.rawPayload = rawPayload;
        this.createdAt = now;
    }

    UUID getId() { return id; }
    PaymentStatus getStatus() { return status; }
}