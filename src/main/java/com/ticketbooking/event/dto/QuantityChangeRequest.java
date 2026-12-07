package com.ticketbooking.event.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/** delta > 0: thêm vé; delta < 0: bớt vé (không được thấp hơn số đã bán). */
public record QuantityChangeRequest(@NotNull Integer delta) {

    @AssertTrue (message = "delta phải khác 0")
    public boolean isNonZero() {
        return delta == null || delta != 0;
    }
}