package com.ticketbooking.event;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.ManyToAny;
import org.hibernate.annotations.OptimisticLock;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity 
@Table(name = "events")
public class Event {
    @Id 
    private UUID id;

    @Column(name = "organizer_id", nullable = false, updatable = false) 
    private UUID organizerId;

    @Column(nullable = false, length = 200)
    private String title;

    private String description;

    @ManyToOne (fetch = FetchType.LAZY, optional = false)
    @JoinColumn (name = "venue_id")
    private Venue venue;

    /**
     * excluded = true: thay đổi bảng nối KHÔNG tự tăng version. Nếu để mặc định, lúc tạo event Hibernate
     * tăng version trong DB lên 1 trong khi object Java vẫn là 0 (đã kiểm chứng bằng log SQL).
     * Mỗi lần sửa vẫn tăng version vì update() luôn gán updatedAt.
     */
    @OptimisticLock(excluded = true)
    @ManyToMany 
    @JoinTable(name = "event_categories",
        joinColumns = @JoinColumn(name = "event_id"),
        inverseJoinColumns = @JoinColumn(name = "category_id"))
    private Set<Category> categories = new HashSet<>();

    @Column(name = "poster_key", length = 300)
    private String posterKey;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "sale_starts_at", nullable = false)
    private Instant saleStartsAt;

    @Column(name = "sale_ends_at", nullable = false)
    private Instant saleEndsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventStatus status;

    /**
     * Dùng Long (có thể null), KHÔNG dùng long. Id là UUID tự gán nên Spring Data dựa vào version
     * để biết entity mới hay cũ: version == null → mới → persist (1 câu INSERT).
     * Nếu là long (mặc định 0), save() tưởng là entity cũ → merge → thêm SELECT + UPDATE, version nhảy lên 1.
     */

    @Version 
    private Long version;

     /** Gán bằng Clock (khôngdùng @CreationTimestamp) để test tua được thời gian. */
     @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Event() {
    }

    private Event(UUID organizerId, Instant now) {
        this.id = UUID.randomUUID();
        this.organizerId = organizerId;
        this.status = EventStatus.DRAFT;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Event mới luôn là DRAFT, organizerId lấy từ JWT chứ không từ request. */
    static Event draft(UUID organizerId, String title, String description, Venue venue, Set<Category> categories,
                       Instant startsAt, Instant saleStartsAt, Instant saleEndsAt, Instant now) {
        Event e = new Event(organizerId, now);
        e.applyInfo(title, description, venue, categories, startsAt, saleStartsAt, saleEndsAt);
        return e;
    }

    // ---------- Quy tắc nghiệp vụ (rich domain model) ----------
    boolean isOwnedBy(UUID userId) {
        return organizerId.equals(userId);
    }

    /** Được sửa khi còn DRAFT, hoặc đã PUBLISHED nhưng chưa tới giờ mở bán. */
    boolean isEditable(Instant now) {
        return status == EventStatus.DRAFT
                || (status == EventStatus.PUBLISHED && now.isBefore(saleStartsAt));
    }

    boolean isOnSale(Instant now) {
        return status == EventStatus.PUBLISHED && !now.isBefore(saleStartsAt) && now.isBefore(saleEndsAt);
    }

    void update(long expectedVersion, String title, String description, Venue venue, Set<Category> categories,
                Instant startsAt, Instant saleStartsAt, Instant saleEndsAt, Instant now) {
        if (expectedVersion != getVersion()) {
            throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION);
        }
        assertEditable(now);
        applyInfo(title, description, venue, categories, startsAt, saleStartsAt, saleEndsAt);
        this.updatedAt = now;                     // luôn "bẩn" → mỗi lần sửa version tăng đúng 1
    }

    void assertEditable(Instant now) {
        if (!isEditable(now)) {
            throw new BusinessException(ErrorCode.EVENT_NOT_EDITABLE);
        }
    }

    void publish(int ticketTypeCount, Instant now) {
        if (status != EventStatus.DRAFT) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Chỉ publish được sự kiện DRAFT");
        }
        if (ticketTypeCount == 0) {
            throw new BusinessException(ErrorCode.EVENT_HAS_NO_TICKET_TYPES);
        }
        if (!saleStartsAt.isAfter(now)) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Thời điểm mở bán phải ở tương lai");
        }
        status = EventStatus.PUBLISHED;
        updatedAt = now;
    }

    void cancel(Instant now) {
        if (status == EventStatus.CANCELLED) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Sự kiện đã bị huỷ");
        }
        status = EventStatus.CANCELLED;
        updatedAt = now;
    }

    private void applyInfo(String title, String description, Venue venue, Set<Category> categories,
                           Instant startsAt, Instant saleStartsAt, Instant saleEndsAt) {
        this.title = title.trim();
        this.description = description;
        this.venue = venue;
        this.categories.clear();                  // giữ nguyên object Set để Hibernate theo dõi thay đổi
        this.categories.addAll(categories);
        this.startsAt = startsAt;
        this.saleStartsAt = saleStartsAt;
        this.saleEndsAt = saleEndsAt;
    }

    public UUID getId() { return id; }
    public UUID getOrganizerId() { return organizerId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Venue getVenue() { return venue; }
    public Set<Category> getCategories() { return categories; }
    public String getPosterKey() { return posterKey; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getSaleStartsAt() { return saleStartsAt; }
    public Instant getSaleEndsAt() { return saleEndsAt; }
    public EventStatus getStatus() { return status; }
    public long getVersion() { return version == null ? 0 : version; }
    public Instant getCreatedAt() { return createdAt; }
}   