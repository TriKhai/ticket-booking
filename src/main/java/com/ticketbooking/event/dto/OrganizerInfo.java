package com.ticketbooking.event.dto;

import java.util.UUID;

/** Thông tin ban tổ chức cho trang admin. null nếu user đã bị xoá khỏi DB (không xảy ra khi có FK). */
public record OrganizerInfo(UUID id, String email, String fullName) {
}
