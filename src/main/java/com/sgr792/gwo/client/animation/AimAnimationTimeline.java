package com.sgr792.gwo.client.animation;

/** Keeps authored ADS clips on the same normalized timeline as gameplay ADS state. */
public final class AimAnimationTimeline {
    private AimAnimationTimeline() {
    }

    /** Progress per client tick, authored duration first and channel speed as the only multiplier. */
    public static float progressPerTick(float durationSeconds, float channelSpeed) {
        float durationTicks = Math.max(1.0F, durationSeconds * 20.0F);
        return Math.max(0.001F, channelSpeed) / durationTicks;
    }

    public static float sampleTime(String stateName, float aimProgress, float duration, float fallbackTime) {
        if (!isTransition(stateName) || duration <= 0.0F) {
            return fallbackTime;
        }
        float progress = Math.clamp(aimProgress, 0.0F, 1.0F);
        return (GunAnimationHandler.AIM_OUT.equals(stateName) ? 1.0F - progress : progress) * duration;
    }

    public static boolean isTransition(String stateName) {
        return GunAnimationHandler.AIM_IN.equals(stateName) || GunAnimationHandler.AIM_OUT.equals(stateName);
    }
}
