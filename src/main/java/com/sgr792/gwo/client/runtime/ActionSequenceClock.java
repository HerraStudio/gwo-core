package com.sgr792.gwo.client.runtime;

import java.util.concurrent.atomic.AtomicLong;

/**
 * One monotonic sequence namespace shared by runtime task generations and client network requests.
 * The values do not need to be contiguous; they only need to never move backwards or be reused.
 */
public final class ActionSequenceClock {
    private static final AtomicLong NEXT = new AtomicLong();

    private ActionSequenceClock() {
    }

    public static long next() {
        return NEXT.updateAndGet(value -> value >= Long.MAX_VALUE - 1L ? 1L : value + 1L);
    }

    /** Records a sequence allocated by another consumer of this same namespace. */
    public static long observe(long sequence) {
        if (sequence <= 0L) return next();
        NEXT.updateAndGet(value -> Math.max(value, sequence));
        return sequence;
    }

    static void resetForTests() {
        NEXT.set(0L);
    }
}
