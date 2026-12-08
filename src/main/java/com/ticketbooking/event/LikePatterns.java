package com.ticketbooking.event;

/** Biến từ khoá người dùng thành mẫu LIKE an toàn: % và _ trong từ khoá được hiểu là ký tự thường. */
final class LikePatterns {
    static final char ESCAPE = '\\';

    private LikePatterns(){}

    static String contains(String keyword) {
        String escaped = keyword.replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
