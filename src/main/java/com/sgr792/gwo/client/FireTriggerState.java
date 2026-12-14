package com.sgr792.gwo.client;

/** Scheduler-visible trigger state; a physical release and a forced stop are distinct. */
final class FireTriggerState {
    private volatile boolean held;
    private volatile boolean burst;
    private volatile boolean firstShot;

    boolean active() { return held || burst || firstShot; }
    boolean burstLatched() { return burst; }
    boolean firstShotPending() { return firstShot; }

    void start(boolean latchBurst) {
        held = true;
        if (latchBurst) burst = true;
    }

    void latchFirstShot() { firstShot = true; }
    void completeFirstShot() { firstShot = false; }

    boolean release() {
        held = false;
        return firstShot;
    }

    void stop() {
        held = false;
        burst = false;
        firstShot = false;
    }
}
