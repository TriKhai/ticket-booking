package com.ticketbooking.event;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * VenueRepository
 */
public interface VenueRepository extends JpaRepository<Venue, UUID> {
}
