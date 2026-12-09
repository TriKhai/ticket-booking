package com.ticketbooking.user;

import jakarta.validation.constraints.NotNull;

/** Boolean (không phải boolean): thiếu field trong body → null → 400, thay vì âm thầm hiểu là false. */
record EnabledRequest(@NotNull Boolean enabled) {
}
