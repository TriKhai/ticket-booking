package com.ticketbooking.event.dto;

import jakarta.validation.constraints.NotNull;

/** Boolean (không phải boolean): thiếu field → null → 400, thay vì âm thầm hiểu là false. */
public record ActiveRequest(@NotNull Boolean active) {
}
