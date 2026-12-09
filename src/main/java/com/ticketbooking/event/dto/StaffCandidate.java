package com.ticketbooking.event.dto;

import java.util.UUID;

/** Một STAFF mà organizer có thể phân công (GET /organizer/staff). Không lộ role/trạng thái khoá. */
public record StaffCandidate(UUID userId, String email, String fullName) {
}
