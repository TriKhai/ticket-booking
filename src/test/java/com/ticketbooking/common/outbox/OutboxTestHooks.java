package com.ticketbooking.common.outbox;

/** Cho test ở package khác chạy 1 lượt gửi outbox (OutboxProcessor là package-private). */
public class OutboxTestHooks {
    private final OutboxProcessor processor;

    OutboxTestHooks(OutboxProcessor processor) {
        this.processor = processor;
    }

    /** Gửi hết các dòng đang tới hạn (lặp từng lô như OutboxPublisher). */
    public void publishPending() {
        while (processor.processBatch() == OutboxProcessor.BATCH) { }
    }
}
