package com.ticketbooking.event;

import com.ticketbooking.common.web.PageResponse;
import com.ticketbooking.event.dto.ActiveRequest;
import com.ticketbooking.event.dto.CategoryCreateRequest;
import com.ticketbooking.event.dto.CategoryResponse;
import com.ticketbooking.event.dto.CategoryUpdateRequest;
import com.ticketbooking.event.dto.VenueRequest;
import com.ticketbooking.event.dto.VenueResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** /api/v1/admin/** đã yêu cầu ADMIN trong SecurityConfig; GET /venues, /venues/**, /categories là công khai. */
@RestController 
@RequestMapping("/api/v1")
class CatalogController {
    private final CatalogService catalog;

    CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    // ---------------------------------------------------------------- Công khai

    /** Chỉ địa điểm đang dùng. Trước đây trả mảng, giờ trả trang: {content, page, size, totalElements, totalPages}. */
    @GetMapping("/venues")
    PageResponse<VenueResponse> venues(@RequestParam(required = false) String q,
                                       @RequestParam(required = false) String city,
                                       @PageableDefault(size = 20, sort = {"city", "name"}) Pageable pageable) {
        return catalog.searchVenues(q, city, true, pageable);
    }

    @GetMapping("/venues/{id}")
    VenueResponse venue(@PathVariable UUID id) {
        return catalog.getVenue(id, true);
    }

    @GetMapping("/categories")
    List<CategoryResponse> categories() {
        return catalog.listCategories(true);
    }

    // ---------------------------------------------------------------- Admin: địa điểm

    /** Admin thấy cả địa điểm đã ẩn; lọc ?active=false để xem riêng các địa điểm đã ẩn. */
    @GetMapping("/admin/venues")
    PageResponse<VenueResponse> adminVenues(@RequestParam(required = false) String q,
                                            @RequestParam(required = false) String city,
                                            @RequestParam(required = false) Boolean active,
                                            @PageableDefault(size = 20, sort = {"city", "name"}) Pageable pageable) {
        return catalog.searchVenues(q, city, active, pageable);
    }

    @GetMapping("/admin/venues/{id}")
    VenueResponse adminVenue(@PathVariable UUID id) {
        return catalog.getVenue(id, false);
    }

    @PostMapping("/admin/venues")
    @ResponseStatus(HttpStatus.CREATED)
    VenueResponse createVenue(@Valid @RequestBody VenueRequest req) {
        return catalog.createVenue(req);
    }

    @PutMapping("/admin/venues/{id}")
    VenueResponse updateVenue(@PathVariable UUID id, @Valid @RequestBody VenueRequest req) {
        return catalog.updateVenue(id, req);
    }

    @PutMapping("/admin/venues/{id}/active")
    VenueResponse setVenueActive(@PathVariable UUID id, @Valid @RequestBody ActiveRequest req) {
        return catalog.setVenueActive(id, req.active());
    }

    /** Chỉ xoá được địa điểm nhập nhầm, chưa có sự kiện nào. Đã có → 409 VENUE_IN_USE, dùng ẩn. */
    @DeleteMapping("/admin/venues/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteVenue(@PathVariable UUID id) {
        catalog.deleteVenue(id);
    }

    // ---------------------------------------------------------------- Admin: thể loại

    @GetMapping("/admin/categories")
    List<CategoryResponse> adminCategories() {
        return catalog.listCategories(false);
    }

    @PostMapping("/admin/categories")
    @ResponseStatus(HttpStatus.CREATED)
    CategoryResponse createCategory(@Valid @RequestBody CategoryCreateRequest req) {
        return catalog.createCategory(req.code(), req.name());
    }

    @PutMapping("/admin/categories/{id}")
    CategoryResponse renameCategory(@PathVariable short id, @Valid @RequestBody CategoryUpdateRequest req) {
        return catalog.renameCategory(id, req.name());
    }

    @PutMapping("/admin/categories/{id}/active")
    CategoryResponse setCategoryActive(@PathVariable short id, @Valid @RequestBody ActiveRequest req) {
        return catalog.setCategoryActive(id, req.active());
    }
}
