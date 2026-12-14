package com.sgr792.gwo.client.render.scope;

/** A locked distance is an immutable measurement, not a tracked target. */
final class RangefinderLockState {
    private double lockedDistance = Double.NaN;

    boolean locked() { return Double.isFinite(lockedDistance); }
    double distance() { return lockedDistance; }
    void clear() { lockedDistance = Double.NaN; }

    Result toggle(boolean aiming, double sample, double maximum) {
        if (!aiming) return Result.NOT_AIMING;
        if (locked()) {
            clear();
            return Result.UNLOCKED;
        }
        if (!Double.isFinite(sample) || sample < 0 || sample > maximum) return Result.NO_TARGET;
        lockedDistance = sample;
        return Result.LOCKED;
    }

    enum Result { NOT_AIMING, NO_TARGET, LOCKED, UNLOCKED }
}
