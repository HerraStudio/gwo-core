package com.sgr792.gwo.client.render.scope;

import java.util.Objects;

/** Display-only hysteresis. Raw validity remains independent so held readings cannot be locked. */
final class RangefinderReadout {
    static final long HOLD_MILLIS = 200;
    private Object target;
    private long meters;
    private long lostAt = -1;
    private boolean present;

    void sample(double distance, Object nextTarget, double maximum, long now) {
        if (!Double.isFinite(distance) || distance < 0 || distance > maximum || nextTarget == null) {
            if (present && lostAt < 0) lostAt = now;
            return;
        }
        if (!present || !Objects.equals(target, nextTarget) || expired(now)
                || Math.abs(distance - meters) > 0.70) {
            meters = Math.round(distance);
        }
        target = nextTarget;
        present = true;
        lostAt = -1;
    }

    boolean expired(long now) { return lostAt >= 0 && (now < lostAt || now - lostAt >= HOLD_MILLIS); }
    boolean held(long now) { return present && lostAt >= 0 && !expired(now); }
    float alpha(long now) {
        if (!present || expired(now)) return 0;
        return lostAt < 0 ? 1 : Math.clamp(1 - (now - lostAt) / (float) HOLD_MILLIS, 0, 1);
    }
    double displayed(long now) { return present && !expired(now) ? meters : Double.NaN; }
    void clear() { target = null; meters = 0; lostAt = -1; present = false; }
}
