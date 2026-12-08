package com.ticketbooking.event;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Khoá chính ghép (event_id, user_id). Quy định của JPA cho class khoá ghép:
 * implements Serializable, có constructor không tham số, và equals/hashCode theo đủ các cột.
 * Record đáp ứng sẵn equals/hashCode; Hibernate 6+ hỗ trợ record làm @Embeddable.
 */
@Embeddable
record EventStaffId(
    @Column(name = "event_id") UUID eventId,
    @Column(name = "user_id") UUID userId
) implements Serializable {

}
