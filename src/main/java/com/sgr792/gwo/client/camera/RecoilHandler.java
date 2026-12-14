package com.sgr792.gwo.client.camera;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.content.GunDefinition;
import org.joml.Vector2f;

public final class RecoilHandler {
    public static final RecoilHandler INSTANCE = new RecoilHandler();
    private final RecoilUpdater recoilUpdater = new RecoilUpdater();
    private GunDefinition activeDefinition;

    private RecoilHandler() {
    }

    public void setDefinition(GunDefinition definition) {
        activeDefinition = definition;
        if (definition == null || !definition.recoilSettings().enabled()) {
            recoilUpdater.clear();
            return;
        }
        recoilUpdater.setRecoilData(RecoilData.from(definition));
    }

    public void update(float deltaSeconds) {
        recoilUpdater.update(deltaSeconds);
    }

    public void onShoot(GunDefinition definition) {
        if (definition == null || !definition.recoilSettings().enabled()) return;
        setDefinition(definition);
        recoilUpdater.onShoot();
        GunWeaponStatus.INSTANCE.markShoot();
    }

    public void applyTransformPost(PoseStack poseStack) {
        recoilUpdater.applyTransformPost(poseStack);
    }

    public Vector2f cameraSpeed() {
        return recoilUpdater.getCameraSpeed();
    }

    public float cameraShakeRoll(float timeSinceShot) {
        return recoilUpdater.getCamShakeZ(timeSinceShot);
    }

    public void sampleCameraShake(org.joml.Vector3f target) {
        recoilUpdater.sampleCameraShake(target);
    }

    public float recoilHeat() {
        return recoilUpdater.getRecoilHeat();
    }

    public float cameraControlSpeed() {
        return recoilUpdater.cameraControlSpeed();
    }

    public void cancelMotionForAction() {
        recoilUpdater.cancelMotionForAction();
    }

    public GunDefinition activeDefinition() {
        return activeDefinition;
    }

    public void clear() {
        activeDefinition = null;
        recoilUpdater.clear();
    }
}
