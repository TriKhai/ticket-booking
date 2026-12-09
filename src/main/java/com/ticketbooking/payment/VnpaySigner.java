package com.ticketbooking.payment;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cách VNPay ký (bản 2.1.0): sắp xếp tham số theo TÊN (a→z), bỏ tham số rỗng, URL-encode giá trị,
 * nối "k=v&k=v" rồi HMAC-SHA512 với HashSecret → chuỗi hex = vnp_SecureHash.
 */
final class VnpaySigner {

    static final String SECURE_HASH = "vnp_SecureHash";
    static final String SECURE_HASH_TYPE = "vnp_SecureHashType";

    private VnpaySigner() {}

    /** Chuỗi đem đi ký. Bỏ vnp_SecureHash(Type) – chữ ký không ký chính nó. */
    static String hashData(Map<String, String> params) {
        SortedMap<String, String> sorted = new TreeMap<>(params);
        sorted.remove(SECURE_HASH);
        sorted.remove(SECURE_HASH_TYPE);
        return sorted.entrySet().stream()
                .filter(e -> e.getValue() != null && !e.getValue().isEmpty())
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.US_ASCII))
                .collect(Collectors.joining("&"));
    }

    static String sign(Map<String, String> params, String secret) {
        return hmacSha512Hex(secret, hashData(params));
    }

    /**
     * So sánh chữ ký bằng MessageDigest.isEqual: thời gian chạy KHÔNG phụ thuộc vị trí ký tự sai đầu tiên
     * (constant-time) → kẻ tấn công không đo thời gian phản hồi để đoán dần từng ký tự chữ ký.
     */
    static boolean verify(Map<String, String> params, String secret) {
        String received = params.get(SECURE_HASH);
        if (received == null) {
            return false;
        }
        byte[] expected = sign(params, secret).getBytes(StandardCharsets.US_ASCII);
        byte[] actual = received.toLowerCase().getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, actual);
    }

    private static String hmacSha512Hex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Không tạo được HMAC-SHA512", e);
        }
    }
}