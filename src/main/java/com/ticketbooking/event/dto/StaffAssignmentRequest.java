package com.ticketbooking.event.dto;

import java.util.Set;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Danh sách ĐẦY ĐỦ STAFF sau khi gán. Gửi [] là bỏ phân công tất cả. */
public record StaffAssignmentRequest(@NotNull @Size (max = 50) Set<@NotNull UUID> userIds) {
}