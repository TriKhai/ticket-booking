package com.ticketbooking.event.dto;


import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Chi tiết công khai: không lộ version, organizerId hay trạng thái nội bộ. */
public record PublicEventDetail(
    UUID id, 
    String title, 
    String description, 
    VenueResponse venue,
                                
    List<String> categories, 
    Instant startsAt, Instant saleStartsAt,
                                
    Instant saleEndsAt, 
    boolean onSale, 
    List<TicketTypeResponse> ticketTypes) {
}