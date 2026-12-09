package com.ticketbooking.event;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

interface EventRepository extends JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event>, EventRepositoryCustom  {

    /** Nạp luôn venue trong cùng câu SQL (LEFT JOIN), tránh N+1 khi hiển thị tên địa điểm. */
    @EntityGraph (attributePaths = "venue")
    Page<Event> findByOrganizerId(UUID organizerId, Pageable pageable);

    /** Chi tiết: nạp venue + categories. */
    @EntityGraph(attributePaths = {"venue", "categories"})
    Optional<Event> findWithDetailsById(UUID id);

    /** Tìm kiếm công khai (Specification) + nạp venue trong cùng câu SQL. Ghi đè method của JpaSpecificationExecutor. */
    @Override
    @EntityGraph(attributePaths = "venue")
    Page<Event> findAll(Specification<Event> spec, Pageable pageable);

    @EntityGraph(attributePaths = "venue")
    List<Event> findByIdIn(Collection<UUID> ids);


    /** Event mà một STAFF được phân công. Subquery trên entity EventStaff, JOIN FETCH venue để tránh N+1. */
    @Query("""
            select e from Event e join fetch e.venue
            where e.id in (select s.id.eventId from EventStaff s where s.id.userId = :userId)
            order by e.startsAt""")
    List<Event> findAssignedToStaff(UUID userId);

    /** Địa điểm đã có sự kiện (mọi trạng thái) thì không xoá được. */
    boolean existsByVenueId(UUID venueId);
}
