package com.ticketbooking.auth;

enum RevokeReason {
    /** Đã dùng để đổi lấy cặp token mới. Bị gửi lại lần nữa = có người khác đang giữ bản sao. */
    ROTATED,
    LOGOUT,
    /** Đăng nhập ở nơi khác (single session). */
    SESSION_REPLACED,
    /** Bị hạ quyền. */
    ROLE_CHANGED,
    REUSE_DETECTED,
    /** Đổi mật khẩu hoặc đặt lại mật khẩu: mọi máy khác phải đăng nhập lại. */
    PASSWORD_CHANGED,
    /** Bị admin khoá tài khoản. */
    ACCOUNT_DISABLED
}