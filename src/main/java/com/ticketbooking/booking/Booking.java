package com.ticketbooking.booking;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "bookings")
class Booking {
    @Id 
    private UUID id;
    
    @Column(name = "user_id", nullable = false, updatable = false) 
    private UUID userId;
    
    @Column(name = "event_id", nullable = false, updatable = false) 
    private UUID eventId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    // total_amount (BigDecimal), hold_expires_at, idempotency_key, request_hash, created_at, updated_at ...
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 0)
    private BigDecimal totalAmount;

    @Column(name = "hold_expires_at", nullable = false)
    private Instant holdExpiresAt;

    @Column(name = "idempotency_key", nullable = false, length = 64, updatable = false)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, length = 64, updatable = false)
    @JdbcTypeCode(SqlTypes.CHAR)
    private String requestHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    

    /** Long (null được) chứ không phải long: id tự gán nên Spring dựa vào version == null để biết "mới" → persist. */
    @Version private Long version;

    /** Items được lưu cùng booking (cascade) – không cần BookingItemRepository. */
    @OneToMany(mappedBy = "booking", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BookingItem> items = new ArrayList<>();

    protected Booking() {}

    /** Factory: booking mới luôn là HELD. */
    static Booking hold(UUID userId, UUID eventId, String idempotencyKey, String requestHash,
                        Instant now, Duration holdTtl) {
        Booking b = new Booking();
        b.id = UUID.randomUUID();
        b.userId = userId;
        b.eventId = eventId;
        b.status = BookingStatus.HELD;
        b.totalAmount = BigDecimal.ZERO;
        b.holdExpiresAt = now.plus(holdTtl);
        b.idempotencyKey = idempotencyKey;
        b.requestHash = requestHash;
        b.createdAt = now;
        b.updatedAt = now;
        return b;
    }

    /** Thêm 1 dòng và cộng tiền – tổng tiền luôn khớp với items. */
    void addItem(UUID ticketTypeId, int quantity, BigDecimal unitPrice) {
        items.add(new BookingItem(this, ticketTypeId, quantity, unitPrice));
        totalAmount = totalAmount.add(unitPrice.multiply(BigDecimal.valueOf(quantity)));
    }

    boolean isOwnedBy(UUID userId) { return this.userId.equals(userId); }

    // ---- getters ----
    public UUID getId() { return id; }
    public UUID getEventId() { return eventId; }
    public BookingStatus getStatus() { return status; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public Instant getHoldExpiresAt() { return holdExpiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public String getRequestHash() { return requestHash; }

    /** Chỉ đọc: muốn thêm dòng phải qua addItem() để totalAmount luôn khớp. */
    public List<BookingItem> getItems() { return Collections.unmodifiableList(items); }
}