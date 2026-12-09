package com.ticketbooking.booking;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.booking.dto.BookingResponse;
import com.ticketbooking.booking.dto.BookingSummary;
import com.ticketbooking.booking.dto.HoldResult;
import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.event.TicketInventory;
import com.ticketbooking.event.dto.SellableTicketType;

@Service
class BookingService {
    private final BookingRepository bookings;
    private final TicketInventory inventory;
    private final BookingProperties props;
    private final Clock clock;
    private final BookingMapper mapper;
    private final BookingExpiryService expiry;

    BookingService(BookingRepository bookings, TicketInventory inventory, BookingProperties props,
                   Clock clock, BookingMapper mapper, BookingExpiryService expiry) {
        this.bookings = bookings;
        this.inventory = inventory;
        this.props = props;
        this.clock = clock;
        this.mapper = mapper;
        this.expiry = expiry;
    }

    @Transactional
    HoldResult hold(UUID userId, String idempotencyKey, HoldRequest req) {
        Instant now = clock.instant();
        String hash = RequestHash.of(req);

        // ① Gửi lại cùng key? → trả booking cũ, KHÔNG trừ vé lần 2
        Optional<Booking> existing = bookings.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), hash);
        }

        // ② Không cho trùng hạng vé trong 1 đơn
        Set<UUID> ids = req.items().stream().map(HoldRequest.Item::ticketTypeId).collect(Collectors.toSet());
        if (ids.size() != req.items().size()) {
            throw new BusinessException(ErrorCode.INVALID_PARAMETER, "Trùng hạng vé trong đơn");
        }

        // ③ Event đang mở bán + hạng vé thuộc đúng event (module event kiểm)
        Map<UUID, SellableTicketType> types = inventory.loadForSale(req.eventId(), ids, now);

        // ④ Mỗi dòng không vượt max_per_order
        for (HoldRequest.Item item : req.items()) {
            if (item.quantity() > types.get(item.ticketTypeId()).maxPerOrder()) {
                throw new BusinessException(ErrorCode.QUANTITY_EXCEEDS_LIMIT, "Vượt số vé tối đa mỗi đơn");
            }
        }

        // ⑤ Giới hạn tổng vé / user / event (chống 1 người ôm hết vé)
        int requested = req.items().stream().mapToInt(HoldRequest.Item::quantity).sum();
        if (bookings.countActiveTickets(userId, req.eventId()) + requested > props.maxTicketsPerUser()) {
            throw new BusinessException(ErrorCode.QUANTITY_EXCEEDS_LIMIT, "Vượt số vé tối đa cho mỗi người");
        }

        // ⑥ Trừ vé THEO THỨ TỰ id (chống deadlock). Thiếu 1 hạng → SOLD_OUT → rollback hết.
        List<HoldRequest.Item> sorted = req.items().stream()
                .sorted(Comparator.comparing(HoldRequest.Item::ticketTypeId)).toList();
        for (HoldRequest.Item item : sorted) {
            inventory.reserve(item.ticketTypeId(), item.quantity());
        }

        // ⑦ Tạo booking SAU khi trừ vé (clearAutomatically đã detach entity cũ – xem Bước 3)
        //    Giá lấy từ DB, KHÔNG từ client.
        Booking booking = Booking.hold(userId, req.eventId(), idempotencyKey, hash, now, props.holdTtl());
        for (HoldRequest.Item item : sorted) {
            booking.addItem(item.ticketTypeId(), item.quantity(), types.get(item.ticketTypeId()).price());
        }

        // ⑧ saveAndFlush: INSERT chạy NGAY → 2 request cùng key song song thì request thua
        //    nổ lỗi UNIQUE tại ĐÂY (trong service), không phải lúc commit.
        bookings.saveAndFlush(booking);
        return new HoldResult(mapper.toResponse(booking), true);
    }

    /** Cùng key: body giống → trả lại (200). Body khác → 422. */
    private HoldResult replay(Booking b, String hash) {
        if (!b.getRequestHash().equals(hash)) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        return new HoldResult(mapper.toResponse(b), false);
    }

    /** Dùng sau khi thua cuộc đua cùng key (Bước 6). Transaction MỚI. */
    @Transactional(readOnly = true)
    Optional<HoldResult> findReplay(UUID userId, String key, HoldRequest req) {
        return bookings.findByUserIdAndIdempotencyKey(userId, key).map(b -> replay(b, RequestHash.of(req)));
    }

    @Transactional(readOnly = true)
    Page<BookingSummary> myBookings(UUID userId, Pageable pageable) {
        return bookings.findByUserId(userId, pageable).map(mapper::toSummary);
    }

    @Transactional(readOnly = true)
    BookingResponse get(UUID userId, UUID bookingId) {
        return bookings.findByIdAndUserId(bookingId, userId).map(mapper::toResponse)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    @Transactional
    BookingResponse cancel(UUID userId, UUID bookingId) {
        bookings.findByIdAndUserId(bookingId, userId)                         // người khác → 404
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (!expiry.releaseIfHeld(bookingId, BookingStatus.CANCELLED, clock.instant())) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_CANCELLABLE); // đã PAID/EXPIRED/CANCELLED
        }
        return get(userId, bookingId);   // đọc lại sau khi UPDATE thẳng xuống DB
    }
}