package com.ticketbooking.event.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Sửa hạng vé. Không có totalQuantity: đổi số lượng dùng PATCH .../quantity (không được giảm dưới số đã bán). */
public record TicketTypeUpdateRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull @PositiveOrZero BigDecimal price,
        @Min(1) @Max(10) int maxPerOrder) {
}
