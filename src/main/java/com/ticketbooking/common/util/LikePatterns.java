package com.ticketbooking.common.util;

/**
 * Biến từ khoá người dùng thành mẫu LIKE an toàn: % và _ trong từ khoá được hiểu là ký tự thường.
 * Public để module user (tìm user cho admin) và event (tìm sự kiện) dùng chung.
 */
public final class LikePatterns {
    public static final char ESCAPE = '\\';

    private LikePatterns() {}

    public static String contains(String keyword) {
        String escaped = keyword.replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
