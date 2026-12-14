package com.sgr792.gwo.client;

/** Render-thread trigger cycle. Waiting never implies a shot or an ammunition reservation. */
final class PreFireCycle {
    enum Decision { START, WAIT, FIRE }
    private String identity = "";
    private long deadline;
    private boolean waiting;
    private boolean primed;

    Decision poll(String gunIdentity, long now, long durationMs) {
        if (!identity.equals(gunIdentity)) {
            reset();
            identity = gunIdentity;
        }
        if (primed) return Decision.FIRE;
        if (!waiting) {
            waiting = true;
            deadline = now + Math.max(0L, durationMs);
            return Decision.START;
        }
        return now >= deadline ? Decision.FIRE : Decision.WAIT;
    }

    void committed(boolean oncePerTrigger) {
        waiting = false;
        primed = oncePerTrigger;
    }

    boolean waiting() { return waiting; }
    boolean sameIdentity(String value) { return identity.equals(value); }

    void reset() {
        identity = "";
        deadline = 0;
        waiting = false;
        primed = false;
    }
}
