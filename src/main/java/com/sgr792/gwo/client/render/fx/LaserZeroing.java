package com.sgr792.gwo.client.render.fx;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Immutable-pose calibration; the returned direction is in emitter-local space. */
final class LaserZeroing {
    private LaserZeroing() { }

    static Vector3f direction(Matrix4f emitter, Matrix4f reference, Vector3f forward,
                              Vector3f referenceForward, float distance, float modelScale) {
        Vector3f original = new Vector3f(forward);
        if (emitter == null || reference == null || !Float.isFinite(distance) || distance <= 0
                || !Float.isFinite(modelScale) || modelScale <= 0
                || !Float.isFinite(emitter.determinant()) || Math.abs(emitter.determinant()) < 1.0E-8F) {
            return original;
        }
        Vector3f axis = reference.transformDirection(new Vector3f(referenceForward));
        if (!Float.isFinite(axis.lengthSquared()) || axis.lengthSquared() < 1.0E-8F) return original;
        Vector3f target = reference.getTranslation(new Vector3f())
                .fma(distance / modelScale, axis.normalize());
        Vector3f local = new Matrix4f(emitter).invert().transformPosition(target);
        if (!Float.isFinite(local.lengthSquared()) || local.lengthSquared() < 1.0E-8F
                || local.dot(forward) <= 0) return original;
        return local.normalize();
    }
}
