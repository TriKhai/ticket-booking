package com.ticketbooking.common.error;

import org.springframework.http.HttpStatus;

/** Mã lỗi nghiệp vụ ổn định để frontend xử lý, không phụ thuộc vào câu chữ của message. */
public enum ErrorCode {
    EMAIL_ALREADY_USED(HttpStatus.CONFLICT, "Email đã được sử dụng"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu không đúng"),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "Refresh token không hợp lệ hoặc đã hết hạn"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy dữ liệu"),
    ROLE_NOT_ASSIGNABLE(HttpStatus.BAD_REQUEST, "Không thể cấp hoặc thay đổi role này"),

    // ---- Mốc 2: sự kiện & danh mục ----
    INVALID_REFERENCE(HttpStatus.BAD_REQUEST, "Dữ liệu tham chiếu không tồn tại"),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "Dữ liệu đã bị người khác thay đổi, vui lòng tải lại"),
    EVENT_NOT_EDITABLE(HttpStatus.CONFLICT, "Sự kiện không còn được phép chỉnh sửa"),
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "Không thể chuyển sang trạng thái này"),
    EVENT_HAS_NO_TICKET_TYPES(HttpStatus.CONFLICT, "Sự kiện phải có ít nhất 1 hạng vé"),
    QUANTITY_BELOW_SOLD(HttpStatus.CONFLICT, "Không thể giảm số vé xuống dưới số đã bán"),

    TICKET_TYPE_NAME_DUPLICATED(HttpStatus.CONFLICT, "Tên hạng vé bị trùng trong sự kiện"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Không có quyền thực hiện"),

    INVALID_PARAMETER(HttpStatus.BAD_REQUEST, "Tham số không hợp lệ"),
    
    INVALID_STAFF(HttpStatus.BAD_REQUEST, "User không phải STAFF hoặc đã bị khoá");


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
