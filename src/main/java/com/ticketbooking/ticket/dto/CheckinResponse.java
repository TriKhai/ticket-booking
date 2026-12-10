package com.ticketbooking.ticket.dto;

import java.time.Instant;
import java.util.UUID;

public record CheckinResponse(UUID ticketId, String ticketTypeName, Instant checkedInAt) {}