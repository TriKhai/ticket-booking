package com.ticketbooking.event.dto;

import com.ticketbooking.event.EventStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EventResponse(UUID id, String title, String description, VenueResponse venue,
                            List<String> categories,          // mã thể loại: ["CONCERT", ...]
                            Instant startsAt, Instant saleStartsAt, Instant saleEndsAt,
                            EventStatus status,
                            long version,                     // client gửi lại khi sửa → chống ghi đè (@Version)
                            List<TicketTypeResponse> ticketTypes) {
}
