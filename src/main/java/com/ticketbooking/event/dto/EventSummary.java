package com.ticketbooking.event.dto;


import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Một dòng trong danh sách sự kiện công khai. minPrice null nếu chưa có hạng vé. */
public record EventSummary(
    UUID id, 
    String title, 
    String venueName, 
    String city, 
    Instant startsAt,                      
    BigDecimal minPrice, 
    boolean onSale
) {}