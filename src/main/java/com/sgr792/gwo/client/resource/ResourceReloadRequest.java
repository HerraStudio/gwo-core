package com.sgr792.gwo.client.resource;

/**
 * Client-thread state for one user reload request. Minecraft 1.21.1 does not complete its
 * returned reload future when it rolls back failed packs, so overlay exit is an unconfirmed
 * outcome rather than an indefinitely running operation or proof of successful loading.
 */
public final class ResourceReloadRequest {
    private long generation;
    private Phase phase = Phase.IDLE;

    public long begin() {
        if (busy()) throw new IllegalStateException("A resource reload is already active");
        phase = Phase.RELOADING;
        return ++generation;
    }

    public boolean complete(long request, boolean success) {
        if (request != generation || phase == Phase.IDLE) return false;
        phase = success ? Phase.COMPLETE : Phase.FAILED;
        return true;
    }

    /** A missing overlay only releases the UI; it cannot confirm which reload result occurred. */
    public boolean observeLoadingOverlay(boolean visible) {
        if (!busy() || visible) return false;
        phase = Phase.UNCONFIRMED;
        return true;
    }

    public boolean busy() { return phase == Phase.RELOADING; }
    public Phase phase() { return phase; }

    public enum Phase { IDLE, RELOADING, COMPLETE, FAILED, UNCONFIRMED }
}
