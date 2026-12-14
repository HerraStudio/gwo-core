package com.sgr792.gwo.client.camera;

import com.sgr792.gwo.content.GunDefinition;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

public final class GunCameraSystem {
    private static final float RECOIL_STEP_SECONDS = 0.01F;
    private static final long RECOIL_STEP_NANOS = 10_000_000L;
    private static final RecoilFrameStepper RECOIL_STEPPER = new RecoilFrameStepper(RECOIL_STEP_NANOS, 10);
    private static Double baseSensitivity;
    private static GunDefinition activeDefinition;

    private GunCameraSystem() {
    }

    public static void onShoot(GunDefinition definition) {
        if (definition == null || !definition.recoilSettings().enabled()) return;
        RecoilHandler.INSTANCE.onShoot(definition);
    }

    public static void tick(GunDefinition definition) {
        activeDefinition = definition;
        if (definition == null || !definition.recoilSettings().enabled()) {
            RecoilHandler.INSTANCE.clear();
            RecoilCameraHandler.INSTANCE.clear();
            restoreSensitivity();
            return;
        }
        RecoilHandler.INSTANCE.setDefinition(definition);
    }

    public static void advanceFrame(long nowNanos) {
        GunDefinition definition = activeDefinition;
        boolean active = definition != null && definition.recoilSettings().enabled();
        RECOIL_STEPPER.advance(nowNanos, active, GunCameraSystem::fixedRecoilStep);
    }

    private static void fixedRecoilStep() {
        RecoilHandler.INSTANCE.update(RECOIL_STEP_SECONDS);
        RecoilCameraHandler.INSTANCE.update(RECOIL_STEP_SECONDS);
    }

    public static void applyShake(GunCameraAnimationHandler handler) {
        // Keep model recoil and game-camera recoil as separate outputs.
        // The game camera is driven by tick()/applyBobbingView(); model kick is kept for renderer use.
    }

    public static void applyBobbingView(PoseStack poseStack, GunDefinition definition) {
        if (definition == null || !definition.recoilSettings().enabled()) return;
        RecoilCameraHandler.INSTANCE.onBobbingView(poseStack);
    }

    public static void applyModelRecoil(PoseStack poseStack, GunDefinition definition) {
        if (definition == null || !definition.recoilSettings().enabled()) return;
        RecoilHandler.INSTANCE.applyTransformPost(poseStack);
    }

    public static float modelFov(GunDefinition definition, float fallback) {
        if (definition == null || !definition.cameraSettings().enabled()) return fallback;
        return definition.cameraSettings().modelFov();
    }

    public static float aimZoom(GunDefinition definition) {
        if (definition == null || !definition.cameraSettings().enabled()) return 1.0F;
        GunWeaponStatus status = GunWeaponStatus.INSTANCE;
        if (!status.isOpticAiming()
                && com.sgr792.gwo.client.animation.RuntimeGunState.cantedAimVisible()) {
            return ironSightZoom(definition.cameraSettings().aimFovMultiplier());
        }
        if (status.isUsingScope()) return status.scopeRate();
        if (status.sightZoom() > 1.0F) return status.sightZoom();
        return ironSightZoom(definition.cameraSettings().aimFovMultiplier());
    }

    static float ironSightZoom(float multiplier) {
        return multiplier > 0.0F && multiplier < 1.0F ? 1.0F / multiplier : 1.0F;
    }

    public static float renderedAimProgress(float partialTick) {
        return GunWeaponStatus.INSTANCE.aimingProgress(partialTick);
    }

    public static void updateAimSensitivity(GunDefinition definition) {
        Minecraft minecraft = Minecraft.getInstance();
        GunWeaponStatus status = GunWeaponStatus.INSTANCE;
        float progress = status.opticAimProgress(1.0F);
        if (progress <= 0.0001F || definition == null || !definition.cameraSettings().enabled()) {
            restoreSensitivity();
            return;
        }
        if (baseSensitivity == null) {
            baseSensitivity = minecraft.options.sensitivity().get();
        }
        float smooth = progress * progress * (3.0F - 2.0F * progress);
        float target = status.isUsingScope()
                ? 1.0F / status.scopeRate()
                : definition.cameraSettings().aimSensitivityMultiplier();
        minecraft.options.sensitivity().set(baseSensitivity * Mth.lerp(smooth, 1.0F, target));
    }

    public static void clear() {
        RecoilHandler.INSTANCE.clear();
        RecoilCameraHandler.INSTANCE.clear();
        RECOIL_STEPPER.reset();
        activeDefinition = null;
    }

    public static float recoilHeat() {
        return RecoilHandler.INSTANCE.recoilHeat();
    }

    public static void cancelModelRecoilForAction() {
        RecoilHandler.INSTANCE.cancelMotionForAction();
    }

    public static void restoreSensitivity() {
        if (baseSensitivity != null) {
            Minecraft.getInstance().options.sensitivity().set(baseSensitivity);
            baseSensitivity = null;
        }
    }
}
