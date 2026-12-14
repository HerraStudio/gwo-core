package com.sgr792.gwo.content;

/**
 * Advances an automatic-fire deadline without accumulating main-thread dispatch latency.
 */
public final class FireCadenceClock {
    private FireCadenceClock() {
    }

    public static long nextDeadline(long previousDeadlineMs, long dispatchedAtMs, long intervalMs) {
        if (intervalMs <= 0L) return 0L;
        if (previousDeadlineMs <= 0L || dispatchedAtMs < previousDeadlineMs) {
            return dispatchedAtMs + intervalMs;
        }

        long latenessMs = dispatchedAtMs - previousDeadlineMs;
        long missedSlots = latenessMs / intervalMs;
        // Keep the authored cadence phase while skipping every slot that can no longer be
        // dispatched. Reanchoring to dispatchedAtMs here would permanently add render-thread
        // latency to all later shots and makes integrated/LAN server fire rates diverge.
        return previousDeadlineMs + (missedSlots + 1L) * intervalMs;
    }
}
