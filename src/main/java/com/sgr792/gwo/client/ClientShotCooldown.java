package com.sgr792.gwo.client;

import com.sgr792.gwo.content.FireCadenceClock;
import com.sgr792.gwo.item.FireMode;
import java.util.HashMap;
import java.util.Map;

/** Shot admission survives trigger release; visual recovery does not own fire cadence. */
final class ClientShotCooldown {
    private final Map<String, Long> deadlines = new HashMap<>();

    boolean ready(String contentId, long nowMs) {
        return remainingMs(contentId, nowMs) == 0L;
    }

    boolean ready(String contentId, long nowMs, FireMode mode) {
        // BURST has its own latched cadence. AUTO must also obey this clock:
        // releasing/restarting the trigger loop must not manufacture an early shot.
        return mode == FireMode.BURST || ready(contentId, nowMs);
    }

    long remainingMs(String contentId, long nowMs) {
        return Math.max(0L, deadlines.getOrDefault(contentId, 0L) - nowMs);
    }

    void committed(String contentId, long nowMs, long intervalMs) {
        deadlines.entrySet().removeIf(entry -> entry.getValue() <= nowMs);
        deadlines.put(contentId, nowMs + Math.max(0L, intervalMs));
    }

    void committed(String contentId, long nowMs, long intervalMs, FireMode mode) {
        if (mode != FireMode.AUTO) {
            committed(contentId, nowMs, intervalMs);
            return;
        }
        long next = FireCadenceClock.nextDeadline(
                deadlines.getOrDefault(contentId, 0L), nowMs, intervalMs);
        deadlines.entrySet().removeIf(entry -> entry.getValue() <= nowMs);
        deadlines.put(contentId, next);
    }

    void clear() {
        deadlines.clear();
    }
}
