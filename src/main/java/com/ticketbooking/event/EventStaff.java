package com.ticketbooking.event;

import java.time.Instant;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * Một dòng phân công. Bảng nối có thêm cột assigned_at nên map thành entity riêng,
 * không dùng @ManyToMany (@ManyToMany chỉ map được bảng nối CHỈ có 2 cột khoá).
 *
 * implements Persistable: id do mình tự gán nên Spring Data không đoán được entity mới hay cũ.
 * Tự trả lời isNew() để save() gọi persist (1 câu INSERT), không merge (SELECT + INSERT).
 */
@Entity 
@Table(name = "event_staff")
class EventStaff  implements  Persistable<EventStaffId>{
    @EmbeddedId 
    private EventStaffId id;

    @Column (name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;
    
    @Transient 
    private boolean isNew = true;

    protected EventStaff() {}

    EventStaff(UUID eventId, UUID userId, Instant assignedAt) {
        this.id = new EventStaffId(eventId, userId);
        this.assignedAt = assignedAt;
    }

    @PostPersist 
    @PostLoad 
    void markNotNew() {   // sau khi đã lưu hoặc đọc từ DB thì không còn "mới"
        this.isNew = false;
    }

    @Override
    public EventStaffId getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    // Getter
    UUID getEventId() { return id.eventId(); }
    UUID getUserId() { return id.userId(); }
    Instant getAssignedAt() { return assignedAt; }

}
