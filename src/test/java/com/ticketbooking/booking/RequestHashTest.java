package com.ticketbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RequestHashTest {

    private final UUID event = UUID.randomUUID();
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void sameItemsInDifferentOrder_sameHash() {
        HoldRequest ab = new HoldRequest(event, List.of(new HoldRequest.Item(a, 1), new HoldRequest.Item(b, 2)));
        HoldRequest ba = new HoldRequest(event, List.of(new HoldRequest.Item(b, 2), new HoldRequest.Item(a, 1)));

        assertThat(RequestHash.of(ab)).isEqualTo(RequestHash.of(ba));
    }

    @Test
    void differentQuantityOrEvent_differentHash() {
        HoldRequest one = new HoldRequest(event, List.of(new HoldRequest.Item(a, 1)));
        HoldRequest two = new HoldRequest(event, List.of(new HoldRequest.Item(a, 2)));
        HoldRequest otherEvent = new HoldRequest(UUID.randomUUID(), List.of(new HoldRequest.Item(a, 1)));

        assertThat(RequestHash.of(one)).isNotEqualTo(RequestHash.of(two));
        assertThat(RequestHash.of(one)).isNotEqualTo(RequestHash.of(otherEvent));
    }

    @Test
    void is64LowercaseHex_fitsCharColumn() {
        assertThat(RequestHash.of(new HoldRequest(event, List.of(new HoldRequest.Item(a, 1)))))
                .matches("[0-9a-f]{64}");
    }
}
