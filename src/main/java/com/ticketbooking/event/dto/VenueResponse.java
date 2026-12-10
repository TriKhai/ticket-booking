package com.ticketbooking.event.dto;

import java.util.UUID;

/** active: API công khai chỉ trả địa điểm đang dùng (luôn true); admin thấy cả địa điểm đã ẩn. */
public record VenueResponse(UUID id, String name, String address, String city, Integer capacity, boolean active) {
}
