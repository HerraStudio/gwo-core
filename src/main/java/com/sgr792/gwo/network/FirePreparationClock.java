package com.sgr792.gwo.network;

/** Monotonic server clock for one preparation; shot commitment never advances the deadline. */
final class FirePreparationClock {
    private final long readyAt;
    private final boolean perTrigger;
    private boolean committed;

    FirePreparationClock(long now, long delayMs, boolean perTrigger) {
        this.readyAt = now + Math.clamp(delayMs, 0L, 60_000L);
        this.perTrigger = perTrigger;
    }

    boolean ready(long now) { return now >= readyAt && (!committed || perTrigger); }
    boolean committed() { return committed; }
    long readyAt() { return readyAt; }
    void commit() { committed = true; }
}
