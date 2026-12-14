package com.sgr792.gwo.client.camera;

public final class MagnifiedFovMath {
    private MagnifiedFovMath() {}

    /** Keep movement-speed FOV pulses out of a fully aimed gun, including iron sights. */
    public static double stableAimBase(double vanillaFov, double configuredFov, float aimProgress) {
        if (!Double.isFinite(vanillaFov) || !Double.isFinite(configuredFov)
                || vanillaFov <= 1 || configuredFov <= 1) return vanillaFov;
        double t = stabilizationWeight(aimProgress);
        return vanillaFov + (configuredFov - vanillaFov) * t;
    }

    /** Stabilize vanilla's tick-driven movement FOV before its camera interpolation spring. */
    public static float stableMovementModifier(float movementModifier, float aimProgress) {
        float t = (float) stabilizationWeight(aimProgress);
        return movementModifier + (1.0F - movementModifier) * t;
    }

    private static double stabilizationWeight(float aimProgress) {
        double t = Math.clamp((aimProgress - ScopeFovTransition.ENTER_START)
                / (1.0 - ScopeFovTransition.ENTER_START), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    /** Interpolates focal length, then converts back to vertical FOV degrees. */
    public static double fovDegrees(double baseFovDegrees, float magnification, float aimProgress) {
        double safeFov = Math.clamp(baseFovDegrees, 1.0, 179.0);
        double progress = Math.clamp(aimProgress, 0.0F, 1.0F);
        progress = progress * progress * (3.0 - 2.0 * progress);
        return fovFromWeight(safeFov, magnification, progress);
    }

    /** Already-shaped blend weight; do not apply another ADS easing curve here. */
    public static double fovFromWeight(double baseFovDegrees, double magnification, double weight) {
        double safeFov = Math.clamp(baseFovDegrees, 1.0, 179.0);
        double zoom = 1.0 + (Math.max(1.0, magnification) - 1.0) * Math.clamp(weight, 0.0, 1.0);
        return Math.toDegrees(2.0 * Math.atan(Math.tan(Math.toRadians(safeFov) * 0.5) / zoom));
    }
}
