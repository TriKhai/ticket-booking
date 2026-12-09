package com.ticketbooking.event.dto;

import com.ticketbooking.event.EventStatus;
import java.time.Instant;
import java.util.UUID;

public record AdminEventSummary(UUID id, String title, String venueName, String city, Instant startsAt,
                                EventStatus status, OrganizerInfo organizer) {
}
