package com.sgr792.gwo.client.camera;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Render-thread scratch state; no per-frame allocations or extra draw passes. */
public final class ProjectionAnimationMath {
    private final Quaternionf before = new Quaternionf();
    private final Quaternionf after = new Quaternionf();
    private final Matrix4f delta = new Matrix4f();
    private final Matrix4f inverseDelta = new Matrix4f();
    private final Matrix4f reference = new Matrix4f();
    private final Matrix4f inverseReference = new Matrix4f();
    private final Matrix4f screenMotion = new Matrix4f();
    private final Matrix4f result = new Matrix4f();

    public void capture(float yawBefore, float pitchBefore, float rollBefore,
                        float yawAfter, float pitchAfter, float rollAfter) {
        float radians = (float) (Math.PI / 180.0);
        // Match Camera.setRotation exactly, including its YXZ order and signs.
        before.rotationYXZ((float) Math.PI - yawBefore * radians,
                -pitchBefore * radians, -rollBefore * radians);
        after.rotationYXZ((float) Math.PI - yawAfter * radians,
                -pitchAfter * radians, -rollAfter * radians);
        after.conjugate().mul(before);
        delta.rotation(after);
        inverseDelta.set(delta).transpose3x3();
    }

    public Matrix4f prepare(Matrix4f projection, double referenceFov, double actualFov) {
        double focalScale = Math.tan(Math.toRadians(actualFov) * 0.5)
                / Math.tan(Math.toRadians(referenceFov) * 0.5);
        reference.set(projection);
        reference.m00((float) (reference.m00() * focalScale));
        reference.m11((float) (reference.m11() * focalScale));
        inverseReference.set(reference).invert();
        // H = P_reference * D * inverse(P_reference).
        screenMotion.set(reference).mul(delta).mul(inverseReference);
        return apply(projection);
    }

    public Matrix4f apply(Matrix4f projection) {
        // The normal Camera still includes D. Cancel it exactly once here, then apply H.
        // P_new * V_animated = H * P_zoom * V_without_authored_rotation.
        result.set(screenMotion).mul(projection).mul(inverseDelta);
        return projection.set(result);
    }
}
