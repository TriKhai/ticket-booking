package com.ticketbooking.event.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Chỉ đổi tên hiển thị; code cố định. */
public record CategoryUpdateRequest(@NotBlank @Size(max = 100) String name) {
}
