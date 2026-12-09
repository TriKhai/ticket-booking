package com.ticketbooking.ticket;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

/**
 * Mã trên QR = base64url(16 byte ticketId) + "." + base64url(16 byte đầu của HMAC-SHA256(secret, ticketId)).
 * Không đoán/làm giả được (thiếu secret), và kiểm được NGAY tại cổng mà chưa cần query DB.
 * Dài 45 ký tự (vừa cột code VARCHAR(64)).
 */
@Component
class TicketCodec {
    private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DEC = Base64.getUrlDecoder();
    private static final int SIG_BYTES = 16;

    private final SecretKeySpec key;

    TicketCodec(TicketProperties props) {
        this.key = new SecretKeySpec(props.signingSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    String encode(UUID ticketId) {
        byte[] id = toBytes(ticketId);
        return ENC.encodeToString(id) + "." + ENC.encodeToString(sign(id));
    }

    /** Chữ ký sai / chuỗi rác → empty. So sánh constant-time (MessageDigest.isEqual). */
    Optional<UUID> decode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String[] parts = code.trim().split("\\.");
        if (parts.length != 2) {
            return Optional.empty();
        }
        try {
            byte[] id = DEC.decode(parts[0]);
            byte[] sig = DEC.decode(parts[1]);
            if (id.length != 16 || !MessageDigest.isEqual(sign(id), sig)) {
                return Optional.empty();
            }
            ByteBuffer buf = ByteBuffer.wrap(id);
            UUID ticketId = new UUID(buf.getLong(), buf.getLong());
            // Base64 có "bit thừa" ở ký tự cuối: "...A" và "...B" có thể giải ra CÙNG byte.
            // Chỉ chấp nhận đúng 1 cách viết (mã do chính mình sinh ra) → 1 vé = 1 chuỗi duy nhất.
            return encode(ticketId).equals(code.trim()) ? Optional.of(ticketId) : Optional.empty();
        } catch (IllegalArgumentException e) {               // base64 hỏng
            return Optional.empty();
        }
    }

    private byte[] sign(byte[] id) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return Arrays.copyOf(mac.doFinal(id), SIG_BYTES);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Không tạo được HMAC-SHA256", e);
        }
    }

    private static byte[] toBytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits())
                .array();
    }
}