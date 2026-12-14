package com.sgr792.gwo.client.animation;

public final class RuntimeGunState {
    private static float adsPoseLimit = 1.0F;
    private static boolean forceExitAds;
    private static float cantedAimProgress;
    private static float lastCantedAimProgress;
    private static float cantedAimVelocity;
    private static boolean cantedAimTarget;
    private static boolean programmaticOpticAdsDepth;
    private static boolean preservedOpticAdsBase;
    private static long structuralGeneration;

    private RuntimeGunState() {
    }

    public static void setAdsPoseLimit(float value) {
        float next = Math.max(0.0F, Math.min(1.0F, value));
        if (Float.compare(adsPoseLimit, next) == 0) return;
        adsPoseLimit = next;
        structuralGeneration++;
    }

    public static float adsPoseLimit() {
        return adsPoseLimit;
    }

    public static void exitAds() {
        if (forceExitAds) return;
        forceExitAds = true;
        structuralGeneration++;
    }

    public static boolean forceExitAds() {
        return forceExitAds;
    }

    /** Advances the programmatic side-aim pose with a stable damped spring. */
    public static void tickCantedAim(boolean target, float response, float damping) {
        lastCantedAimProgress = cantedAimProgress;
        if (cantedAimTarget != target) {
            cantedAimTarget = target;
        }
        float omega = Math.max(0.1F, response);
        float zeta = Math.max(0.05F, damping);
        float dt = 1.0F / 20.0F;
        float targetValue = target ? 1.0F : 0.0F;
        float f = 1.0F + 2.0F * dt * zeta * omega;
        float oo = omega * omega;
        float hoo = dt * oo;
        float hhoo = dt * hoo;
        float inverse = 1.0F / (f + hhoo);
        float next = (f * cantedAimProgress + dt * cantedAimVelocity
                + hhoo * targetValue) * inverse;
        float velocity = (cantedAimVelocity + hoo * (targetValue - cantedAimProgress)) * inverse;
        if (Math.abs(targetValue - next) < 0.0001F && Math.abs(velocity) < 0.0001F) {
            next = targetValue;
            velocity = 0.0F;
        }
        // Keep a small, bounded amount of spring travel beyond the logical endpoints.
        // The pose renderer uses this raw value to produce the weighted settle seen in
        // a physical shoulder transition; gameplay/FOV/recoil readers receive the
        // normalized accessor below and therefore remain strictly within 0..1.
        cantedAimProgress = Math.clamp(next, -0.12F, 1.12F);
        cantedAimVelocity = velocity;
    }

    public static boolean cantedAimTarget() {
        return cantedAimTarget;
    }

    /** Both interpolation endpoints must have settled before capturing a side-aim basis. */
    public static boolean cantedAimSettled() {
        return cantedAimTarget && cantedAimProgress == 1.0F
                && lastCantedAimProgress == 1.0F && cantedAimVelocity == 0.0F;
    }

    public static boolean cantedAimVisible() {
        return Math.abs(cantedAimProgress) > 0.0001F || cantedAimTarget;
    }

    public static float cantedAimProgress() {
        return Math.clamp(cantedAimProgress, 0.0F, 1.0F);
    }

    public static float cantedAimProgress(float partialTick) {
        return Math.clamp(cantedAimPoseProgress(partialTick), 0.0F, 1.0F);
    }

    /** Raw visual spring value, including the small entry/exit overshoot. */
    public static float cantedAimPoseProgress(float partialTick) {
        return net.minecraft.util.Mth.lerp(Math.clamp(partialTick, 0.0F, 1.0F),
                lastCantedAimProgress, cantedAimProgress);
    }

    public static void setCantedOpticHandoff(boolean programmaticDepth, boolean preservedBase) {
        if (programmaticOpticAdsDepth == programmaticDepth
                && preservedOpticAdsBase == preservedBase) return;
        programmaticOpticAdsDepth = programmaticDepth;
        preservedOpticAdsBase = preservedBase;
        structuralGeneration++;
    }

    public static boolean programmaticOpticAdsDepth() {
        return programmaticOpticAdsDepth;
    }

    public static boolean preservedOpticAdsBase() {
        return preservedOpticAdsBase;
    }

    public static void clear() {
        if (Float.compare(adsPoseLimit, 1.0F) != 0 || forceExitAds
                || cantedAimProgress != 0.0F || cantedAimTarget
                || programmaticOpticAdsDepth || preservedOpticAdsBase) {
            structuralGeneration++;
        }
        adsPoseLimit = 1.0F;
        forceExitAds = false;
        cantedAimProgress = 0.0F;
        lastCantedAimProgress = 0.0F;
        cantedAimVelocity = 0.0F;
        cantedAimTarget = false;
        programmaticOpticAdsDepth = false;
        preservedOpticAdsBase = false;
    }

    public static long structuralGeneration() {
        return structuralGeneration;
    }
}
