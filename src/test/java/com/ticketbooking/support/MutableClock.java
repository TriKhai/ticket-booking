package com.ticketbooking.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

public class MutableClock extends Clock {

    private volatile Instant now;
    private final ZoneId zone = ZoneOffset.UTC;

    public MutableClock(Instant start) {
        this.now = start;
    }

    public void advance(Duration d) {
        now = now.plus(d);
    }

    public void setInstant(Instant instant) {
        now = instant;
    }

    @Override
    public ZoneId getZone() {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'getZone'");
    }

    @Override
    public Instant instant() {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'instant'");
    }

    @Override
    public Clock withZone(ZoneId zone) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'withZone'");
    }
    
}
