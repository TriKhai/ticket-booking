package com.ticketbooking.ticket.dto;

import java.time.Instant;
import java.util.UUID;

public record TicketResponse(UUID id, UUID bookingId, UUID eventId, String eventTitle, Instant startsAt,
                             String ticketTypeName, String code, String status, Instant checkedInAt) {}