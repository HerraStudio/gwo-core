package com.sgr792.gwo.client.camera;

import org.joml.Matrix4f;

/** One frame's authored-camera projection. Hand, GUI and offscreen projections are not hooked. */
public final class CameraAnimationProjection {
    public static final CameraAnimationProjection INSTANCE = new CameraAnimationProjection();
    private final ProjectionAnimationMath math = new ProjectionAnimationMath();
    private boolean captured;
    private boolean referenceValid;
    private boolean prepared;
    private double referenceFov;
    private double actualFov;

    private CameraAnimationProjection() {}

    public void beginFrame() {
        captured = false;
        referenceValid = false;
        prepared = false;
    }

    public void capture(float yaw, float pitch, float roll, float nextYaw, float nextPitch, float nextRoll) {
        if (yaw == nextYaw && pitch == nextPitch && roll == nextRoll) return;
        if (!Float.isFinite(yaw + pitch + roll + nextYaw + nextPitch + nextRoll)) return;
        math.capture(yaw, pitch, roll, nextYaw, nextPitch, nextRoll);
        captured = true;
    }

    public void referenceFov(double fov) {
        referenceValid = Double.isFinite(fov) && fov > 1 && fov < 179;
        referenceFov = fov;
    }

    public double worldFov(double fov, boolean eligible) {
        actualFov = fov;
        if (!eligible) {
            captured = false;
            return fov;
        }
        return actualFov;
    }

    public Matrix4f worldProjection(Matrix4f projection) {
        if (!captured || !referenceValid
                || !Double.isFinite(actualFov) || actualFov <= 1 || actualFov >= 179
                || Math.abs(actualFov - referenceFov) < 1e-5) return projection;
        math.prepare(projection, referenceFov, actualFov);
        prepared = true;
        return projection;
    }

    public Matrix4f cullingProjection(Matrix4f projection) {
        if (!prepared) return projection;
        math.apply(projection);
        return projection;
    }

}
