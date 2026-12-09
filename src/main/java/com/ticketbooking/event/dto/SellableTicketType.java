package com.ticketbooking.event.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record SellableTicketType(
    UUID id, 
    String name, 
    BigDecimal price, 
    int maxPerOrder
) {}