package com.ticketbooking.event;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;

/**
 * Một chỗ duy nhất trả lời "người này có quyền gì với event này".
 * canScanTickets là public để module ticket (Task 5.2 soát vé) dùng, không cần biết bảng event_staff.
 */
@Service 
public class EventAccessService {
    private final EventRepository events;
    private final EventStaffRepository staff;

    EventAccessService(EventRepository events, EventStaffRepository staff) {
        this.events = events;
        this.staff = staff;
    }

    /** Không tồn tại và "không phải của bạn" đều trả 404: không để lộ event của người khác có tồn tại. */
    Event requireOwned(UUID organizerId, UUID eventId) {
        return events.findWithDetailsById(eventId)
                .filter(e -> e.isOwnedBy(organizerId))
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    /** Chỉ ORGANIZER chủ event, hoặc STAFF đang được phân công cho event, mới được soát vé. */
    @Transactional(readOnly = true)
    public boolean canScanTickets(UUID eventId, UUID userId) {
        boolean isOwner = events.findById(eventId).map(e -> e.isOwnedBy(userId)).orElse(false);
        return isOwner || staff.existsById(new EventStaffId(eventId, userId));
    }
}
