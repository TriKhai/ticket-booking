package com.ticketbooking.booking;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.stream.Collectors;

/** "Vân tay" của body đặt vé: cùng Idempotency-Key mà hash khác → 422. */
final class RequestHash {

    private RequestHash() {}

    /** Sắp xếp items trước → gửi [A,B] hay [B,A] vẫn ra cùng hash. */
    static String of(HoldRequest req) {
        String canonical = req.eventId() + "|" + req.items().stream()
                .sorted(Comparator.comparing(HoldRequest.Item::ticketTypeId))
                .map(i -> i.ticketTypeId() + ":" + i.quantity())
                .collect(Collectors.joining(","));
        return sha256Hex(canonical);
    }

    /** SHA-256 → 64 ký tự hex, khớp cột CHAR(64). Cùng cách TokenService.hash. */
    private static String sha256Hex(String s) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM thiếu SHA-256", e);   // không xảy ra: SHA-256 là bắt buộc
        }
    }
}
