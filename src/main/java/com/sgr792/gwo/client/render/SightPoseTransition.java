package com.sgr792.gwo.client.render;

public final class SightPoseTransition {
    private static final float SWITCH_SPEED = 8.0F;
    private static final float DEFAULT_TRANSITION_SECONDS = 1.0F / SWITCH_SPEED;
    private static final float AIMED_THRESHOLD = 0.99F;
    private static final float MAX_DELTA_SECONDS = 0.05F;

    private String key = "";
    private float switchProgress = 1.0F;
    private long lastNanos;
    private boolean initialized;

    public float updateSwitchWeight(String nextKey, float aimProgress, long nowNanos) {
        return updateSwitchWeight(nextKey, aimProgress, DEFAULT_TRANSITION_SECONDS, nowNanos);
    }

    public float updateSwitchWeight(String nextKey, float aimProgress,
                                    float transitionSeconds, long nowNanos) {
        String normalizedKey = nextKey == null ? "" : nextKey;
        boolean keyChanged = !normalizedKey.equals(key);
        boolean fullyAimed = aimProgress >= AIMED_THRESHOLD;
        if (keyChanged) {
            key = normalizedKey;
            lastNanos = nowNanos;
            switchProgress = initialized && fullyAimed ? 0.0F : 1.0F;
            initialized = true;
            return easeOutCubic(switchProgress);
        }
        if (!fullyAimed) {
            switchProgress = 1.0F;
            lastNanos = nowNanos;
            return easeOutCubic(switchProgress);
        }
        float deltaSeconds = lastNanos == 0L ? 0.0F
                : Math.min((nowNanos - lastNanos) / 1_000_000_000.0F, MAX_DELTA_SECONDS);
        lastNanos = nowNanos;
        float duration = Math.clamp(transitionSeconds, 0.01F, 2.0F);
        switchProgress = Math.min(1.0F, switchProgress + deltaSeconds / duration);
        return easeOutCubic(switchProgress);
    }

    private static float easeOutCubic(float value) {
        float clamped = Math.clamp(value, 0.0F, 1.0F);
        float remaining = 1.0F - clamped;
        return 1.0F - remaining * remaining * remaining;
    }
}
