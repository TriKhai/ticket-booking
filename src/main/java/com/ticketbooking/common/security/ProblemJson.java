package com.ticketbooking.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Ghi body ProblemDetail (RFC 9457) cho lỗi 401/403 sinh ra trong FILTER của Spring Security.
 * Các lỗi này xảy ra trước khi vào controller nên @RestControllerAdvice không bắt được.
 * Viết JSON tay vì chỉ có vài field cố định do mình kiểm soát (không chứa dữ liệu người dùng, trừ path đã escape).
 */
final class ProblemJson {

    private ProblemJson() {
    }

    static void write(HttpServletRequest request, HttpServletResponse response, int status, String title,
                      String code, String detail) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String json = "{\"type\":\"about:blank\",\"title\":" + quote(title) + ",\"status\":" + status
                + ",\"detail\":" + quote(detail) + ",\"instance\":" + quote(request.getRequestURI())
                + ",\"code\":" + quote(code) + "}";
        response.getWriter().write(json);
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}
