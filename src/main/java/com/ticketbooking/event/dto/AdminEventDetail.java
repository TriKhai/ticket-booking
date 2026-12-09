package com.ticketbooking.event.dto;

/** Chi tiết cho admin = đúng chi tiết organizer thấy (event) + ai là ban tổ chức (organizer). */
public record AdminEventDetail(EventResponse event, OrganizerInfo organizer) {
}
