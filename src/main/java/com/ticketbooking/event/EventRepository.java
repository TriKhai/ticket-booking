package com.ticketbooking.event;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface EventRepository extends JpaRepository<Event, UUID> {

    /** Nạp luôn venue trong cùng câu SQL (LEFT JOIN), tránh N+1 khi hiển thị tên địa điểm. */
    @EntityGraph (attributePaths = "venue")
    Page<Event> findByOrganizerId(UUID organizerId, Pageable pageable);

    /** Chi tiết: nạp venue + categories. */
    @EntityGraph(attributePaths = {"venue", "categories"})
    Optional<Event> findWithDetailsById(UUID id);
}