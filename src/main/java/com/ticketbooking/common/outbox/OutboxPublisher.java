package com.ticketbooking.common.outbox;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Bean riêng, KHÔNG @Transactional (giống HoldExpiryJob): mỗi lô 1 transaction ngắn bên OutboxProcessor. */
@Component
class OutboxPublisher {
    private final OutboxProcessor processor;

    OutboxPublisher(OutboxProcessor processor) {
        this.processor = processor;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval:5s}")
    void run() {
        int n;
        do {
            n = processor.processBatch();
        } while (n == OutboxProcessor.BATCH);
    }
}