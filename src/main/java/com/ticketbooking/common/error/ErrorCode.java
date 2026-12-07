package com.ticketbooking.common.error;

import org.springframework.http.HttpStatus;

/** Mã lỗi nghiệp vụ ổn định để frontend xử lý, không phụ thuộc vào câu chữ của message. */
public enum ErrorCode {
    EMAIL_ALREADY_USED(HttpStatus.CONFLICT, "Email đã được sử dụng"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu không đúng"),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "Refresh token không hợp lệ hoặc đã hết hạn"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy dữ liệu"),
    ROLE_NOT_ASSIGNABLE(HttpStatus.BAD_REQUEST, "Không thể cấp hoặc thay đổi role này");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}
