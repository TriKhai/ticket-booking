package com.ticketbooking.event.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** code: chữ in hoa, số, gạch dưới (vd. STAND_UP_COMEDY) – dùng trong URL lọc nên phải "sạch". */
public record CategoryCreateRequest(
        @NotBlank @Size(max = 30) @Pattern(regexp = "[A-Z][A-Z0-9_]*", message = "Chỉ gồm A-Z, 0-9, _ và bắt đầu bằng chữ")
        String code,
        @NotBlank @Size(max = 100) String name) {
}
