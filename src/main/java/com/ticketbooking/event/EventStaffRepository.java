package com.ticketbooking.event;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * EventStaffRepository
 */
public interface EventStaffRepository extends JpaRepository<EventStaff, EventStaffId> {
    /** "id.eventId": Spring Data đi vào field eventId bên trong khoá ghép id. */
    List<EventStaff> findByIdEventId(UUID eventId);
    
}
