package com.ticketbooking.booking;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Bean riêng, KHÔNG @Transactional: mỗi lô là 1 transaction riêng bên BookingExpiryService (khái niệm 2.8). */
@Component
class HoldExpiryJob {
    private static final Logger log = LoggerFactory.getLogger(HoldExpiryJob.class);
    private final BookingExpiryService expiry;

    HoldExpiryJob(BookingExpiryService expiry) {
        this.expiry = expiry;
    }

    /** fixedDelay: chờ X giây SAU KHI lần trước xong → không bao giờ 2 lần chạy chồng nhau. */
    @Scheduled(fixedDelayString = "${app.booking.expiry-scan:15s}")
    void run() {
        int total = 0, n;
        do {
            n = expiry.expireBatch();      // mỗi lô 1 transaction riêng → khoá ngắn
            total += n;
        } while (n == BookingExpiryService.BATCH);   // lô đầy → có thể còn → chạy tiếp
        if (total > 0) log.info("Đã nhả vé cho {} booking hết hạn", total);
    }
}
