package com.warehouse.common;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** A clock that only moves when told to. Used by the demo and the tests to control "now". */
public final class ManualClock extends Clock {
    private Instant now;
    private final ZoneId zone;

    public ManualClock(LocalDateTime start) {
        this(start.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    }

    private ManualClock(Instant now, ZoneId zone) {
        this.now = now;
        this.zone = zone;
    }

    public void set(LocalDateTime time) {
        this.now = time.toInstant(ZoneOffset.UTC);
    }

    public void advanceMinutes(long minutes) {
        this.now = now.plusSeconds(minutes * 60);
    }

    @Override public ZoneId getZone() { return zone; }
    @Override public Clock withZone(ZoneId zone) { return new ManualClock(now, zone); }
    @Override public Instant instant() { return now; }
}
