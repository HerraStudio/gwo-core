package com.sgr792.gwo.client.camera;

final class MuzzleFlashLightPulse {
    static final float DURATION_SECONDS = 0.1F;
    private static final float PEAK_INTENSITY = 2.5F;

    private MuzzleFlashLightPulse() {
    }

    static float intensity(boolean enabled, float secondsFromLastShoot) {
        return intensity(enabled, secondsFromLastShoot, DURATION_SECONDS, PEAK_INTENSITY);
    }

    static float intensity(boolean enabled, float secondsFromLastShoot,
                           float durationSeconds, float peakIntensity) {
        float duration = Math.max(0.001F, durationSeconds);
        if (!enabled || secondsFromLastShoot < 0.0F || secondsFromLastShoot >= duration) {
            return 0.0F;
        }
        float age = secondsFromLastShoot / duration;
        float decay = 1.0F - age * age * (3.0F - 2.0F * age);
        return decay * Math.max(0.0F, peakIntensity);
    }
}
