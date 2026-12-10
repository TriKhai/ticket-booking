package com.ticketbooking.event.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record TicketTypeRequest(
        @NotBlank @Size (max = 100) String name,
        @NotNull @PositiveOrZero BigDecimal price,
        @Positive int totalQuantity,
        @Min (1) @Max(10) int maxPerOrder) {
}