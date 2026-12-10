package com.ticketbooking.common.outbox;

import java.util.UUID;

/** 1 dòng outbox đưa cho handler. payloadJson: handler tự đọc thành record của nó. */
public record OutboxMessage(long id, UUID aggregateId, String eventType, String payloadJson, int attempts) {}