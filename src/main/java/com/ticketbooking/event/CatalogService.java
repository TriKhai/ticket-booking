package com.ticketbooking.event;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.event.dto.CategoryResponse;
import com.ticketbooking.event.dto.VenueRequest;
import com.ticketbooking.event.dto.VenueResponse;

@Service 
class CatalogService {
    private final VenueRepository venues;
    private final CategoryRepository categories;
    private final EventMapper mapper;
    
    CatalogService(VenueRepository venues, CategoryRepository categories, EventMapper mapper) {
        this.venues = venues;
        this.categories = categories;
        this.mapper = mapper;
    }

    @Transactional 
    VenueResponse createVenue(VenueRequest req) {
        Venue venue = venues.save(new Venue(req.name().trim(), req.address().trim(), req.city().trim(), req.capacity()));
        // return EventDtos.venue(venue);
        return mapper.toResponse(venue);
    }

    @Transactional 
    VenueResponse updateVenue(UUID id, VenueRequest req) {
        Venue venue = venues.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        venue.update(req.name().trim(), req.address().trim(), req.city().trim(), req.capacity());
        // return EventDtos.venue(venue);
        return mapper.toResponse(venue);
    }

    @Transactional(readOnly = true)
    List<VenueResponse> listVenues() {
        // return venues.findAll(Sort.by("city", "name")).stream().map(EventDtos::venue).toList();
        return venues.findAll(Sort.by("city", "name")).stream().map(mapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    List<CategoryResponse> listCategories() {
        // return categories.findAll(Sort.by("id")).stream().map(EventDtos::category).toList();
        return categories.findAll(Sort.by("id")).stream().map(mapper::toResponse).toList();
    }

    /** Id không tồn tại → 400 rõ ràng, thay vì để lỗi khoá ngoại bay lên thành 500. */
    Venue requireVenue(UUID id) {
        return venues.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFERENCE, "Địa điểm không tồn tại"));
    }

    Set<Category> requireCategories(Collection<Short> ids) {
        List<Category> found = categories.findAllById(ids);
        if (found.size() != new HashSet<>(ids).size()) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "Có thể loại không tồn tại");
        }
        return new HashSet<>(found);
    }
}
