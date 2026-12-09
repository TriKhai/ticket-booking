package com.ticketbooking.booking;

import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import com.ticketbooking.booking.dto.BookingResponse;
import com.ticketbooking.booking.dto.BookingSummary;

/**
 * MapStruct chỉ đọc getter PUBLIC. unmappedTargetPolicy = ERROR: DTO thêm field mà quên map → build lỗi.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
interface BookingMapper {

    /** items: MapStruct tự dùng toItem() cho từng phần tử của getItems(). */
    BookingResponse toResponse(Booking booking);

    BookingSummary toSummary(Booking booking);

    BookingResponse.Item toItem(BookingItem item);
}
