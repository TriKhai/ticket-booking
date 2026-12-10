package com.ticketbooking.common.util;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;

import jakarta.persistence.criteria.CriteriaBuilder.In;

/**
 * Đọc tham số kiểu Map<String, String> (query string) thành đúng kiểu Java.
 * Quy tắc: không có key (null) và có key nhưng rỗng ("", "  ") đều nghĩa là "không lọc" → trả null.
 */
public final class MapUtil {
    private MapUtil() {}
    
    public static <T> T getObject(Map<String, String> params, String key, Class<T> type) {
        String raw = params.get(key);
        if (raw == null || raw.isBlank()) {
            return null;
        }

        String value = raw.trim();

        try {
            Object converted;
            if (type == String.class) {
                converted = value;
            } else if (type == Long.class) {
                converted = Long.valueOf(value);
            } else if (type == Integer.class) {
                converted = Integer.valueOf(value);
            } else if (type == BigDecimal.class) {
                converted = new BigDecimal(value);
            } else if (type == Boolean.class) {
                converted = parseBoolean(value);
            } else if (type == UUID.class) {
                converted = UUID.fromString(value);
            } else if (type == Instant.class) {
                converted = Instant.parse(value);
            } else {
                throw new IllegalArgumentException("MapUtil chưa hỗ trợ kiểu " + type.getSimpleName());
            }

            return type.cast(converted);

        } catch (IllegalArgumentException | java.time.format.DateTimeParseException e) {
                if (e.getMessage() != null && e.getMessage().startsWith("MapUtil")) {
                    throw (IllegalArgumentException) e;          // lỗi lập trình, không phải lỗi của client
                }
                throw new BusinessException(ErrorCode.INVALID_PARAMETER, "Tham số '" + key + "' không hợp lệ");

        }
    }

    private static Boolean parseBoolean(String value) {
        if (value.equalsIgnoreCase("true")) {
            return true;
        }
        if (value.equalsIgnoreCase("false")) {
            return false;
        }
        throw new IllegalArgumentException("not a boolean");     // Boolean.valueOf("abc") trả false: quá dễ dãi
    }
}
