package com.ticketbooking.booking;

/**
 * Cho test ở package KHÁC (payment, ticket) gọi job hết hạn – HoldExpiryJob là package-private.
 * Dùng: @Import(BookingTestHooks.class) rồi @Autowired BookingTestHooks hooks.
 */
public class BookingTestHooks {
    private final HoldExpiryJob job;

    BookingTestHooks(HoldExpiryJob job) {
        this.job = job;
    }

    /** Chạy job nhả vé tới khi hết lô (như @Scheduled chạy 1 lượt). */
    public void runExpiryJob() {
        job.run();
    }
}