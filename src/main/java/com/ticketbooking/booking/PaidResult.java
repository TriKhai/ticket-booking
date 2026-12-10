package com.ticketbooking.booking;

/** Kết quả khi cổng thanh toán báo "đã trả tiền" cho 1 booking. */
public enum PaidResult {
    /** HELD → PAID bình thường. */
    PAID,
    /** Đã EXPIRED nhưng còn vé → giữ lại vé, chuyển PAID (thanh toán đến muộn). */
    PAID_LATE,
    /** Đã hết hạn và hết vé (hoặc khách đã huỷ) → REFUNDED, phải hoàn tiền. */
    REFUNDED,
    /** Đã PAID/REFUNDED từ trước → không làm gì. */
    ALREADY_FINAL
}