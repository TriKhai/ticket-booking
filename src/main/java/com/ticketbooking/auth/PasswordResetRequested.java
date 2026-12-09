package com.ticketbooking.auth;

/** Phát trong transaction; mail chỉ được gửi SAU KHI commit (PasswordResetMailer), không gửi link của token chưa lưu. */
record PasswordResetRequested(String email, String fullName, String rawToken) {
}
