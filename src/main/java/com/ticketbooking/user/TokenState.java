package com.ticketbooking.user;

/** Đúng 2 cột cần để kiểm tra access token: không nạp cả entity User cho mỗi request. */
public record TokenState(int tokenVersion, boolean enabled) {
    
}
