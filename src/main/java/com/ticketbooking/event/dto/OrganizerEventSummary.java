package com.ticketbooking.event.dto;

import com.ticketbooking.event.EventStatus;
import java.time.Instant;
import java.util.UUID;

public record OrganizerEventSummary(UUID id, String title, String venueName,
                                    Instant startsAt, EventStatus status) {
}