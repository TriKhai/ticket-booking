package com.ticketbooking.event.dto;

import java.time.Instant;
import java.util.UUID;

public record StaffResponse(
    UUID userId, 
    String email, 
    String fullName, 
    Instant assignedAt) {
}