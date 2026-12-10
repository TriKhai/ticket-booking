package com.ticketbooking.event;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.common.util.LikePatterns;
import com.ticketbooking.common.web.PageResponse;
import com.ticketbooking.event.dto.CategoryResponse;
import com.ticketbooking.event.dto.VenueRequest;
import com.ticketbooking.event.dto.VenueResponse;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service 
class CatalogService {
    private final VenueRepository venues;
    private final CategoryRepository categories;
    private final EventRepository events;
    private final EventMapper mapper;
    
    CatalogService(VenueRepository venues, CategoryRepository categories, EventRepository events, EventMapper mapper) {
        this.venues = venues;
        this.categories = categories;
        this.events = events;
        this.mapper = mapper;
    }

    // ---------------------------------------------------------------- Địa điểm

    @Transactional 
    VenueResponse createVenue(VenueRequest req) {
        Venue venue = venues.save(new Venue(req.name().trim(), req.address().trim(), req.city().trim(), req.capacity()));
        return mapper.toResponse(venue);
    }

    @Transactional 
    VenueResponse updateVenue(UUID id, VenueRequest req) {
        Venue venue = loadVenue(id);
        venue.update(req.name().trim(), req.address().trim(), req.city().trim(), req.capacity());
        return mapper.toResponse(venue);
    }

    /**
     * Danh sách có phân trang + lọc. Công khai gọi với active = true (chỉ thấy địa điểm đang dùng);
     * admin truyền null để thấy cả địa điểm đã ẩn.
     */
    @Transactional(readOnly = true)
    PageResponse<VenueResponse> searchVenues(String q, String city, Boolean active, Pageable pageable) {
        List<Specification<Venue>> specs = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            String pattern = LikePatterns.contains(q.trim());
            specs.add((root, query, cb) -> ((HibernateCriteriaBuilder) cb)
                    .ilike(root.get("name"), pattern, LikePatterns.ESCAPE));
        }
        if (city != null && !city.isBlank()) {
            String c = city.trim().toLowerCase(Locale.ROOT);
            specs.add((root, query, cb) -> cb.equal(cb.lower(root.get("city")), c));
        }
        if (active != null) {
            specs.add((root, query, cb) -> cb.equal(root.get("active"), active));
        }
        return PageResponse.from(venues.findAll(Specification.allOf(specs), pageable).map(mapper::toResponse));
    }

    /** onlyActive = true cho API công khai: địa điểm đã ẩn → 404 như không tồn tại. */
    @Transactional(readOnly = true)
    VenueResponse getVenue(UUID id, boolean onlyActive) {
        return venues.findById(id)
                .filter(v -> !onlyActive || v.isActive())
                .map(mapper::toResponse)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    @Transactional
    VenueResponse setVenueActive(UUID id, boolean active) {
        Venue venue = loadVenue(id);
        venue.setActive(active);
        return mapper.toResponse(venue);
    }

    /** Chỉ xoá được địa điểm chưa có sự kiện nào (kể cả DRAFT/CANCELLED). Có rồi → 409, dùng ẩn thay thế. */
    @Transactional
    void deleteVenue(UUID id) {
        Venue venue = loadVenue(id);
        if (events.existsByVenueId(id)) {
            throw new BusinessException(ErrorCode.VENUE_IN_USE);
        }
        try {
            venues.delete(venue);
            venues.flush();              // flush ngay: có event vừa được tạo song song → lỗi FK xảy ra TẠI ĐÂY
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.VENUE_IN_USE);
        }
    }

    // ---------------------------------------------------------------- Thể loại

    /** onlyActive = true cho API công khai (dropdown chọn thể loại). */
    @Transactional(readOnly = true)
    List<CategoryResponse> listCategories(boolean onlyActive) {
        List<Category> list = onlyActive ? categories.findByActiveTrueOrderByIdAsc() : categories.findAll(Sort.by("id"));
        return list.stream().map(mapper::toResponse).toList();
    }

    @Transactional
    CategoryResponse createCategory(String code, String name) {
        if (categories.existsByCodeIgnoreCase(code)) {
            throw new BusinessException(ErrorCode.CATEGORY_CODE_DUPLICATED);
        }
        try {
            return mapper.toResponse(categories.saveAndFlush(new Category(code, name.trim())));
        } catch (DataIntegrityViolationException e) {      // 2 admin tạo cùng mã cùng lúc: UNIQUE(code) chặn
            throw new BusinessException(ErrorCode.CATEGORY_CODE_DUPLICATED);
        }
    }

    @Transactional
    CategoryResponse renameCategory(short id, String name) {
        Category category = loadCategory(id);
        category.rename(name.trim());
        return mapper.toResponse(category);
    }

    @Transactional
    CategoryResponse setCategoryActive(short id, boolean active) {
        Category category = loadCategory(id);
        category.setActive(active);
        return mapper.toResponse(category);
    }

    // ---------------------------------------------------------------- Dùng khi tạo / sửa sự kiện

    /** Sự kiện MỚI chỉ chọn được địa điểm đang dùng. Id sai hoặc đã ẩn → 400 rõ ràng, không để FK thành 500. */
    Venue requireVenue(UUID id) {
        Venue venue = venues.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFERENCE, "Địa điểm không tồn tại"));
        if (!venue.isActive()) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "Địa điểm đã ngừng sử dụng");
        }
        return venue;
    }

    /** Khi SỬA sự kiện: giữ nguyên địa điểm cũ thì vẫn được, kể cả khi địa điểm đó vừa bị ẩn. */
    Venue requireVenue(UUID id, Venue current) {
        return current != null && current.getId().equals(id) ? current : requireVenue(id);
    }

    Set<Category> requireCategories(Collection<Short> ids) {
        return requireCategories(ids, Set.of());
    }

    /** Thể loại đã ẩn chỉ được giữ lại nếu sự kiện vốn đã có nó (current); không thêm mới được. */
    Set<Category> requireCategories(Collection<Short> ids, Set<Category> current) {
        List<Category> found = categories.findAllById(ids);
        if (found.size() != new HashSet<>(ids).size()) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "Có thể loại không tồn tại");
        }
        Set<Short> currentIds = new HashSet<>();
        current.forEach(c -> currentIds.add(c.getId()));
        if (found.stream().anyMatch(c -> !c.isActive() && !currentIds.contains(c.getId()))) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "Có thể loại đã ngừng sử dụng");
        }
        return new HashSet<>(found);
    }

    private Venue loadVenue(UUID id) {
        return venues.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private Category loadCategory(short id) {
        return categories.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }
}
