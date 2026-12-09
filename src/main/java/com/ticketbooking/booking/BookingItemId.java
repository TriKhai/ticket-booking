package com.ticketbooking.booking;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
record BookingItemId (
    @Column(name = "booking_id") UUID bookingId,
    @Column(name = "ticket_type_id") UUID ticketTypeId) implements Serializable 
{
    
}
