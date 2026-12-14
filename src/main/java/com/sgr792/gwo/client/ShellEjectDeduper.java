package com.sgr792.gwo.client;

final class ShellEjectDeduper {
    private static final long NO_TICK = Long.MIN_VALUE;

    private final long shotWindowMs;
    private long lastShotRequestMs = Long.MIN_VALUE;
    private long lastShotGameTime = NO_TICK;

    ShellEjectDeduper(long shotWindowMs) {
        this.shotWindowMs = Math.max(0L, shotWindowMs);
    }

    boolean allowShotRequest(long gameTime) {
        return gameTime == NO_TICK || gameTime != lastShotGameTime;
    }

    void onShotRequested(long nowMs, long gameTime) {
        lastShotRequestMs = nowMs;
        lastShotGameTime = gameTime;
    }

    void onShotRequested(long nowMs) {
        onShotRequested(nowMs, NO_TICK);
    }

    boolean allowAnimationEject(long nowMs, int pendingShots) {
        if (pendingShots > 0) return false;
        if (lastShotRequestMs == Long.MIN_VALUE) return true;
        return nowMs - lastShotRequestMs > shotWindowMs;
    }

    void clear() {
        lastShotRequestMs = Long.MIN_VALUE;
        lastShotGameTime = NO_TICK;
    }
}
