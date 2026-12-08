package com.ticketbooking.event;

import com.ticketbooking.event.dto.CategoryResponse;
import com.ticketbooking.event.dto.EventResponse;
import com.ticketbooking.event.dto.EventSummary;
import com.ticketbooking.event.dto.OrganizerEventSummary;
import com.ticketbooking.event.dto.PublicEventDetail;
import com.ticketbooking.event.dto.TicketTypeResponse;
import com.ticketbooking.event.dto.VenueResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

/**
 * MapStruct sinh class EventMapperImpl LÚC BIÊN DỊCH (xem target/generated-sources/annotations).
 * unmappedTargetPolicy = ERROR: DTO thêm field mà quên map → build thất bại, không phải lỗi lúc chạy.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
interface EventMapper {

    VenueResponse toResponse(Venue venue);

    CategoryResponse toResponse(Category category);

    TicketTypeResponse toResponse(TicketType ticketType);

    @Mapping(target = "venueName", source = "venue.name")
    OrganizerEventSummary toOrganizerSummary(Event event);

    /** Nhiều tham số nguồn: field lấy từ event, riêng "ticketTypes" khớp tên tham số thứ hai. */
    EventResponse toResponse(Event event, List<TicketType> ticketTypes);

    @Mapping(target = "venueName", source = "event.venue.name")
    @Mapping(target = "city", source = "event.venue.city")
    @Mapping(target = "minPrice", source = "ticketTypes")
    @Mapping(target = "onSale", expression = "java(event.isOnSale(now))")
    EventSummary toPublicSummary(Event event, List<TicketType> ticketTypes, Instant now);

    @Mapping(target = "onSale", expression = "java(event.isOnSale(now))")
    PublicEventDetail toPublicDetail(Event event, List<TicketType> ticketTypes, Instant now);

    /** MapStruct tự dùng method này mỗi khi cần đổi Set<Category> → List<String>. */
    default List<String> categoryCodes(Set<Category> categories) {
        return categories.stream().sorted(Comparator.comparing(Category::getId)).map(Category::getCode).toList();
    }

    /** ... và method này khi cần đổi List<TicketType> → BigDecimal (giá thấp nhất). */
    default BigDecimal minPrice(List<TicketType> ticketTypes) {
        return ticketTypes.stream().map(TicketType::getPrice).min(Comparator.naturalOrder()).orElse(null);
    }
}