package com.sgr792.gwo.client.animation;

/** Movement-only side-aim tuning; leaves ordinary ADS and authored poses unchanged. */
final class CantedMovementProfile {
    private CantedMovementProfile() {}

    static float blend(float progress) {
        float t = Math.clamp(progress, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    static float horizontalScale(float blend) { return 1.0F - 0.45F * blend; }
    static float verticalScale(float blend) { return 1.0F - 0.35F * blend; }
    static float rotationScale(float blend) { return 1.0F - 0.75F * blend; }

    // Keep some turn inertia without swinging the emitter around the side-aim reticle.
    static float turnScale(float blend) { return 1.0F - 0.85F * blend; }

    static float viewRoll(float authoredRoll, float blend) {
        // Clamp screen roll to 0.35 degrees so strafe inertia cannot sweep the aim point.
        return Math.clamp(authoredRoll * 0.30F, -0.006108652F, 0.006108652F) * blend;
    }
}
