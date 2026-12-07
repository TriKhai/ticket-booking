package com.ticketbooking.event;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ticketbooking.event.dto.CategoryResponse;
import com.ticketbooking.event.dto.VenueRequest;
import com.ticketbooking.event.dto.VenueResponse;

import jakarta.validation.Valid;

@RestController 
@RequestMapping("/api/v1")
class CatalogController {
    private final CatalogService catalog;

    CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/venues")
    List<VenueResponse> venues() {
        return catalog.listVenues();
    }

    @GetMapping("/categories")
    List<CategoryResponse> categories() {
        return catalog.listCategories();
    }

    @PostMapping("/admin/venues")                     // /api/v1/admin/** đã yêu cầu ADMIN trong SecurityConfig
    @ResponseStatus(HttpStatus.CREATED)
    VenueResponse createVenue(@Valid @RequestBody VenueRequest req) {
        return catalog.createVenue(req);
    }

    @PutMapping("/admin/venues/{id}")
    VenueResponse updateVenue(@PathVariable UUID id, @Valid @RequestBody VenueRequest req) {
        return catalog.updateVenue(id, req);
    }
}
