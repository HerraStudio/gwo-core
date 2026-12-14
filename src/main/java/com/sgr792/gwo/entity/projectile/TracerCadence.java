package com.sgr792.gwo.entity.projectile;

/**
 * Shooter-based tracer cadence. A value of -1 disables tracers, zero renders every
 * round, and positive values render every {@code interval + 1} rounds.
 */
public final class TracerCadence {
    private TracerCadence() {
    }

    public static boolean visible(long shotSequence, int tracerCountInterval) {
        if (tracerCountInterval < 0 || shotSequence <= 0L) return false;
        return Math.floorMod(shotSequence, (long) tracerCountInterval + 1L) == 0L;
    }
}
