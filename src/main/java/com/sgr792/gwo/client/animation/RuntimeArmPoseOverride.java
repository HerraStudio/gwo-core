package com.sgr792.gwo.client.animation;

public final class RuntimeArmPoseOverride {
    private static OverridePose left;
    private static OverridePose right;

    private RuntimeArmPoseOverride() {
    }

    public static void set(String leftHolder, String rightHolder, float blendTicks, float durationSeconds) {
        long expiresAt = durationSeconds <= 0.0F ? 0L : System.currentTimeMillis() + (long) (durationSeconds * 1000.0F);
        if (leftHolder != null && !leftHolder.isBlank()) {
            left = new OverridePose(leftHolder, blendTicks, expiresAt);
        }
        if (rightHolder != null && !rightHolder.isBlank()) {
            right = new OverridePose(rightHolder, blendTicks, expiresAt);
        }
    }

    public static OverridePose left() {
        left = live(left);
        return left;
    }

    public static OverridePose right() {
        right = live(right);
        return right;
    }

    public static void clear() {
        left = null;
        right = null;
    }

    private static OverridePose live(OverridePose pose) {
        if (pose == null || pose.expiresAtMs() == 0L || System.currentTimeMillis() <= pose.expiresAtMs()) {
            return pose;
        }
        return null;
    }

    public record OverridePose(String holderBone, float blendTicks, long expiresAtMs) {}
}
