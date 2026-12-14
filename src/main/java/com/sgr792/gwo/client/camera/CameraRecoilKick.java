package com.sgr792.gwo.client.camera;

import org.joml.Vector3f;

/** Transient view rotation, separate from the player's accumulated aim recoil. */
final class CameraRecoilKick {
    private final CameraRecoilRoll pitch = new CameraRecoilRoll();
    private final CameraRecoilRoll lateral = new CameraRecoilRoll();

    void kick(float cameraImpact, float lateralImpulse, float aimProgress) {
        // Use the actual shot's vertical impulse: zero vertical recoil stays zero, while
        // randomness only controls the lateral component. Never restart either spring.
        float aimScale = 1.0F - 0.5F * Math.clamp(aimProgress, 0.0F, 1.0F);
        pitch.kick(Math.clamp(cameraImpact * 3.5F, 0.0F, 0.9F) * aimScale);
        lateral.kick(lateralImpulse);
    }

    void update(float seconds) {
        pitch.update(seconds);
        lateral.update(seconds);
    }

    void sample(float alpha, Vector3f target) {
        float side = lateral.sample(alpha);
        // Negative view-space X rotation moves the scene down as the camera kicks up.
        target.set(-2.0F * pitch.sample(alpha), 0.25F * side, 0.4F * side);
    }

    float sampleRoll(float alpha) {
        return 0.4F * lateral.sample(alpha);
    }

    void clear() {
        pitch.clear();
        lateral.clear();
    }
}
