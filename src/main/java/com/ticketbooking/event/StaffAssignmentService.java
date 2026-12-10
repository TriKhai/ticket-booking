package com.ticketbooking.event;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.event.dto.EventResponse;
import com.ticketbooking.event.dto.OrganizerEventSummary;
import com.ticketbooking.event.dto.StaffCandidate;
import com.ticketbooking.event.dto.StaffResponse;
import com.ticketbooking.user.Role;
import com.ticketbooking.user.User;
import com.ticketbooking.user.UserRepository;
import com.ticketbooking.user.UserSpecifications;

@Service 
class StaffAssignmentService {
    private final EventAccessService access;
    private final EventStaffRepository staff;
    private final EventRepository events;
    private final UserRepository users;
    private final EventMapper mapper;
    private final Clock clock;
    private final TicketTypeRepository ticketTypes;

    StaffAssignmentService(
        EventAccessService access, 
        EventStaffRepository staff, 
        EventRepository events,
        UserRepository users, 
        EventMapper mapper, 
        Clock clock,
        TicketTypeRepository ticketTypes) {

        this.access = access;
        this.staff = staff;
        this.events = events;
        this.users = users;
        this.mapper = mapper;
        this.clock = clock;
        this.ticketTypes = ticketTypes;
    }

    /** Tối đa bao nhiêu kết quả cho ô tìm nhân viên: đủ cho autocomplete, không cho tải cả danh bạ. */
    static final int CANDIDATE_LIMIT = 20;

    /**
     * STAFF đang hoạt động để organizer chọn khi phân công (PUT .../staff cần userIds).
     * q tìm trong email và họ tên; không có q thì trả 20 người đầu theo tên.
     */
    @Transactional(readOnly = true)
    List<StaffCandidate> staffCandidates(String q) {
        List<Specification<User>> specs = new java.util.ArrayList<>();
        specs.add(UserSpecifications.hasRole(Role.STAFF));
        specs.add(UserSpecifications.isEnabled(true));
        if (q != null && !q.isBlank()) specs.add(UserSpecifications.emailOrNameContains(q));
        return users.findAll(Specification.allOf(specs), PageRequest.of(0, CANDIDATE_LIMIT, Sort.by("fullName", "email")))
                .map(u -> new StaffCandidate(u.getId(), u.getEmail(), u.getFullName()))
                .getContent();
    }

    /** STAFF xem chi tiết event mình được giao (giờ, địa điểm, hạng vé). Không được giao → 404 như không tồn tại. */
    @Transactional(readOnly = true)
    EventResponse assignedEventDetail(UUID staffUserId, UUID eventId) {
        if (!staff.existsById(new EventStaffId(eventId, staffUserId))) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        Event event = events.findWithDetailsById(eventId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        return mapper.toResponse(event, ticketTypes.findByEventIdOrderByPriceAsc(eventId));
    }

    @Transactional(readOnly = true) 
    List<StaffResponse> list(UUID organizerId, UUID eventId) {
        access.requireOwned(organizerId, eventId);
        return toResponses(staff.findByIdEventId(eventId));
    }
    
    /**
     * "Gán lại toàn bộ": so danh sách mới với hiện tại,
     * chỉ xoá người bị bớt và chỉ thêm người mới, trong 1 transaction. Người giữ nguyên không bị đụng tới
     * (assigned_at của họ không đổi).
     */
    @Transactional
    List<StaffResponse> replace(UUID organizerId, UUID eventId, Set<UUID> userIds) {
        Event event = access.requireOwned(organizerId, eventId);
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new BusinessException(ErrorCode.EVENT_NOT_EDITABLE);
        }

        List<User> found = users.findAllById(userIds);
        if (found.size() != userIds.size()) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "Có user không tồn tại");
        }
        
        if (found.stream().anyMatch(u -> u.getRole() != Role.STAFF || !u.isEnabled())) {
            throw new BusinessException(ErrorCode.INVALID_STAFF);
        }

        List<EventStaff> current = staff.findByIdEventId(eventId);
        Set<UUID> currentIds = current.stream().map(EventStaff::getUserId).collect(Collectors.toSet());

        List<EventStaff> toRemove = current.stream().filter(s -> !userIds.contains(s.getUserId())).toList();
        Instant now = clock.instant();
        List<EventStaff> toAdd = userIds.stream().filter(id -> !currentIds.contains(id))
                .map(id -> new EventStaff(eventId, id, now)).toList();

        staff.deleteAll(toRemove);
        staff.saveAll(toAdd);
        staff.flush();
        return toResponses(staff.findByIdEventId(eventId));
    }

    @Transactional(readOnly = true)
    List<OrganizerEventSummary> myAssignedEvents(UUID staffUserId) {
        return events.findAssignedToStaff(staffUserId).stream().map(mapper::toOrganizerSummary).toList();
    }


    private List<StaffResponse> toResponses(List<EventStaff> assignments) {
        Map<UUID, User> byId = users.findAllById(assignments
                .stream()
                .map(EventStaff::getUserId).toList())
                .stream()
                .collect(Collectors
                .toMap(User::getId, Function.identity()));
        return assignments.stream()
                .sorted(Comparator.comparing(EventStaff::getAssignedAt).thenComparing(EventStaff::getUserId))
                .map(s -> {
                    User u = byId.get(s.getUserId());
                    return new StaffResponse(u.getId(), u.getEmail(), u.getFullName(), s.getAssignedAt());
                })
                .toList();
    }
}
