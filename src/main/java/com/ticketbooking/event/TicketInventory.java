package com.ticketbooking.event;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.event.dto.SellableTicketType;

@Service
public class TicketInventory {
    private final EventRepository events;
    private final TicketTypeRepository ticketTypes;

    // constructor ...
    TicketInventory(EventRepository events, TicketTypeRepository ticketTypes) {
        this.events = events;
        this.ticketTypes = ticketTypes;
    }

    /**
     * Kiểm tra event đang mở bán và mọi hạng vé thuộc đúng event đó.
     * Trả DTO (không trả entity) để module booking không phụ thuộc vào entity của event.
     */
    @Transactional(readOnly = true)
    public Map<UUID, SellableTicketType> loadForSale(UUID eventId, Collection<UUID> ticketTypeIds, Instant now) {
        Event event = events.findById(eventId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (!event.isOnSale(now)) {                       // PUBLISHED và now trong [saleStartsAt, saleEndsAt)
            throw new BusinessException(ErrorCode.EVENT_NOT_ON_SALE);
        }
        List<TicketType> found = ticketTypes.findAllById(ticketTypeIds).stream()
                .filter(t -> t.getEventId().equals(eventId))   // hạng vé của event KHÁC coi như không tồn tại
                .toList();
        if (found.size() != ticketTypeIds.size()) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "Có hạng vé không thuộc sự kiện này");
        }
        return found.stream().collect(Collectors.toMap(TicketType::getId,
                t -> new SellableTicketType(t.getId(), t.getName(), t.getPrice(), t.getMaxPerOrder())));
    }

    /**
     * MANDATORY: bắt buộc chạy TRONG transaction của người gọi. Trừ thiếu 1 hạng → ném lỗi →
     * transaction của người gọi rollback → các hạng đã trừ trước được hoàn tự động.
     * Người gọi PHẢI sắp xếp theo ticketTypeId trước (chống deadlock).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reserve(UUID ticketTypeId, int quantity) {
        if (ticketTypes.tryReserve(ticketTypeId, quantity) == 0) {
            throw new BusinessException(ErrorCode.SOLD_OUT);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void release(UUID ticketTypeId, int quantity) {
        if (ticketTypes.release(ticketTypeId, quantity) == 0) {
            // Không bao giờ được xảy ra nếu code đúng: nhả nhiều hơn đã trừ
            throw new IllegalStateException("Nhả vé vượt total cho ticketType " + ticketTypeId);
        }
    }


    /**
     * Mốc 4 – thanh toán đến muộn: trừ TẤT CẢ hạng hoặc không trừ gì, KHÔNG ném lỗi.
     * Vì sao không dùng reserve()? reserve() ném BusinessException qua proxy @Transactional → Spring đánh dấu
     * transaction của người gọi "rollback-only" → không thể bắt lỗi rồi đi tiếp (ghi REFUNDED) được nữa.
     * SortedMap: duyệt theo thứ tự id (chống deadlock). Thiếu 1 hạng → tự trả lại các hạng đã trừ.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean tryReserveAll(SortedMap<UUID, Integer> quantities) {
        List<Map.Entry<UUID, Integer>> done = new ArrayList<>();
        for (Map.Entry<UUID, Integer> e : quantities.entrySet()) {
            if (ticketTypes.tryReserve(e.getKey(), e.getValue()) == 0) {
                done.forEach(d -> ticketTypes.release(d.getKey(), d.getValue()));
                return false;
            }
            done.add(e);
        }
        return true;
    }
}