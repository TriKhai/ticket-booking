package com.ticketbooking.event.dto;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Dùng cho cả tạo mới và sửa. Khi sửa, ticketTypes bị bỏ qua và version là bắt buộc. */
public record EventRequest (
        @NotBlank @Size(max = 200) String title,
        @Size(max = 5000) String description,
        @NotNull UUID venueId,
        @NotEmpty @Size(max = 3) Set<Short> categoryIds,
        @NotNull @Future Instant startsAt,
        @NotNull Instant saleStartsAt,
        @NotNull Instant saleEndsAt,
        @Size(max = 10) List<@Valid TicketTypeRequest> ticketTypes,
        Long version
) {
    /** Kiểm tra chéo giữa các field. DB cũng có CHECK, nhưng lỗi 400 ở đây rõ ràng hơn lỗi constraint. */
    @AssertTrue(message = "Phải có saleStartsAt < saleEndsAt <= startsAt")
    public boolean isValidTimeline() {
        if (startsAt == null || saleStartsAt == null || saleEndsAt == null) {
            return true;                           // để @NotNull báo lỗi, không báo trùng 2 lần
        }
        return saleStartsAt.isBefore(saleEndsAt) && !saleEndsAt.isAfter(startsAt);
    }

    public List<TicketTypeRequest> ticketTypesOrEmpty() {
        return ticketTypes == null ? List.of() : ticketTypes;
    }

    
    
}

