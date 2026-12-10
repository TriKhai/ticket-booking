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
    
    INVALID_STAFF(HttpStatus.BAD_REQUEST, "User không phải STAFF hoặc đã bị khoá"),

    // ---- Bổ sung Mốc 2: quản trị & tài khoản ----
    USER_NOT_MODIFIABLE(HttpStatus.BAD_REQUEST, "Không thể thay đổi tài khoản này"),
    VENUE_IN_USE(HttpStatus.CONFLICT, "Địa điểm đã có sự kiện, chỉ có thể ẩn"),
    CATEGORY_CODE_DUPLICATED(HttpStatus.CONFLICT, "Mã thể loại đã tồn tại"),
    TICKET_TYPE_IN_USE(HttpStatus.CONFLICT, "Hạng vé đã có người đặt, không thể xoá"),
    WRONG_PASSWORD(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng"),
    INVALID_RESET_TOKEN(HttpStatus.BAD_REQUEST, "Link đặt lại mật khẩu không hợp lệ hoặc đã hết hạn"),

    // ---- Đặt vé ----
    SOLD_OUT(HttpStatus.CONFLICT, "Không đủ vé"),
    EVENT_NOT_ON_SALE(HttpStatus.CONFLICT, "Sự kiện chưa mở bán hoặc đã ngừng bán"),
    QUANTITY_EXCEEDS_LIMIT(HttpStatus.BAD_REQUEST, "Vượt quá số vé tối đa cho phép"),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency-Key đã được dùng cho một yêu cầu khác"),
    BOOKING_NOT_CANCELLABLE(HttpStatus.CONFLICT, "Chỉ huỷ được booking đang giữ chỗ"),

    // ---- Payment ----
    BOOKING_NOT_PAYABLE(HttpStatus.CONFLICT, "Booking không còn ở trạng thái chờ thanh toán"),

    // ---- Checkin ----
    INVALID_TICKET(HttpStatus.BAD_REQUEST, "Mã vé không hợp lệ"),
    TICKET_WRONG_EVENT(HttpStatus.CONFLICT, "Vé không thuộc sự kiện này"),
    ALREADY_CHECKED_IN(HttpStatus.CONFLICT, "Vé đã được soát trước đó"),
    TICKET_VOIDED(HttpStatus.CONFLICT, "Vé đã bị huỷ");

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
