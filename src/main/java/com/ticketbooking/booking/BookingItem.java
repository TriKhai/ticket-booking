package com.ticketbooking.booking;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "booking_items")
class BookingItem {
    @EmbeddedId 
    private BookingItemId id;

    /** Cột booking_id đã nằm trong id → ở đây chỉ ĐỌC (insertable/updatable = false), tránh map 1 cột 2 lần. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", insertable = false, updatable = false)
    private Booking booking;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 0)
    private BigDecimal unitPrice;            // giá CHỐT lúc giữ chỗ

    protected BookingItem() {}

    BookingItem(Booking booking, UUID ticketTypeId, int quantity, BigDecimal unitPrice) {
        this.id = new BookingItemId(booking.getId(), ticketTypeId);
        this.booking = booking;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    /** public: MapStruct chỉ đọc getter public. */
    public UUID getTicketTypeId() { return id.ticketTypeId(); }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }


}
