package com.ticketbooking.ticket;

import java.util.UUID;

record RefundPayload(UUID bookingId, String email, String fullName, String reason) {}