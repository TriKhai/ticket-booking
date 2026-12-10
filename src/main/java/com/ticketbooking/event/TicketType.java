package com.ticketbooking.event;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity 
@Table(name = "ticket_types")
public class TicketType {
    @Id 
    private UUID id;

    /** Chỉ giữ id của event, không map @ManyToOne Event: đơn giản, không có proxy, không N+1. */
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(nullable = false, length = 100)
    private String name;

     @Column(nullable = false, precision = 12, scale = 0)
    private BigDecimal price;                 // tiền luôn dùng BigDecimal, không dùng double

    /**
     * Hai cột số lượng KHÔNG BAO GIỜ được ghi qua entity (updatable = false).
     * Mọi thay đổi đi qua câu UPDATE có điều kiện (TicketTypeRepository), để không ghi đè số vé đã bán.
     */

    @Column(name = "total_quantity", nullable = false, updatable = false)
    private int totalQuantity;

    @Column(name = "available_quantity", nullable = false, updatable = false)
    private int availableQuantity;

    @Column(name = "max_per_order", nullable = false)
    private int maxPerOrder;

    /**
     * Dùng Long (có thể null), KHÔNG dùng long. Id là UUID tự gán nên Spring Data dựa vào version
     * để biết entity mới hay cũ: version == null → mới → persist (1 câu INSERT).
     * Nếu là long (mặc định 0), save() tưởng là entity cũ → merge → thêm SELECT + UPDATE, version nhảy lên 1.
     */
    @Version 
    private Long version;

    protected TicketType() {
    }

    TicketType(UUID eventId, String name, BigDecimal price, int totalQuantity, int maxPerOrder) {
        this.id = UUID.randomUUID();
        this.eventId = eventId;
        this.name = name.trim();
        this.price = price;
        this.totalQuantity = totalQuantity;
        this.availableQuantity = totalQuantity;  // lúc tạo: chưa bán vé nào
        this.maxPerOrder = maxPerOrder;
    }

    /**
     * Sửa thông tin hiển thị / bán. KHÔNG đụng tới số lượng: số lượng đổi qua adjustQuantity (UPDATE có điều kiện).
     * @Version vẫn bảo vệ: đang có người đặt vé (tăng version bằng SQL) thì lần lưu này bị từ chối → 409.
     */
    void update(String name, BigDecimal price, int maxPerOrder) {
        this.name = name.trim();
        this.price = price;
        this.maxPerOrder = maxPerOrder;
    }

    /** Chưa ai giữ/mua vé nào của hạng này. */
    boolean isUntouched() {
        return availableQuantity == totalQuantity;
    }

    public UUID getId() { return id; }
    public UUID getEventId() { return eventId; }
    public String getName() { return name; }
    public BigDecimal getPrice() { return price; }
    public int getTotalQuantity() { return totalQuantity; }
    public int getAvailableQuantity() { return availableQuantity; }
    public int getMaxPerOrder() { return maxPerOrder; }
    public long getVersion() { return version == null ? 0 : version; }
}
