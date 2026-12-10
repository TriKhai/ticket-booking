package com.ticketbooking.payment;


import java.util.Optional;
import java.util.UUID;

/**
 * vnp_TxnRef = bookingId bỏ dấu "-" (32 ký tự hex): ngắn, chỉ chữ + số, đổi ngược lại được ra UUID.
 * Mỗi booking chỉ có 1 mã → VNPay coi các lần bấm "thanh toán" lại là cùng 1 đơn.
 */
final class TxnRef {

    private TxnRef() {}

    static String of(UUID bookingId) {
        return bookingId.toString().replace("-", "");
    }

    static Optional<UUID> parse(String ref) {
        if (ref == null || !ref.matches("[0-9a-fA-F]{32}")) {
            return Optional.empty();
        }
        String s = ref.toLowerCase();
        return Optional.of(UUID.fromString(s.substring(0, 8) + "-" + s.substring(8, 12) + "-" + s.substring(12, 16)
                + "-" + s.substring(16, 20) + "-" + s.substring(20)));
    }
}