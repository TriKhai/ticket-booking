package com.ticketbooking.event.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record TicketTypeResponse(UUID id, String name, BigDecimal price,
                                 int totalQuantity, int availableQuantity, int maxPerOrder) {
}