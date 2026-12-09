package com.ticketbooking.payment;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.ticketbooking.booking.BookingRefunded;

/**
 * Booking REFUNDED (huỷ sự kiện / thanh toán đến muộn mà hết vé) → các khoản đã thu thành REFUNDED (chờ hoàn).
 * Gọi API hoàn tiền thật của VNPay để sau (ghi rõ trong README) – ở mức portfolio "đánh dấu + thông báo" là đủ.
 */
@Component
class PaymentRefundListener {
    private final PaymentRepository payments;

    PaymentRefundListener(PaymentRepository payments) {
        this.payments = payments;
    }

    @EventListener
    void onRefunded(BookingRefunded event) {
        payments.markRefunded(event.bookingId());
    }
}