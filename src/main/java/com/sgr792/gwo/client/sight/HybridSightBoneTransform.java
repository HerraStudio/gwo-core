package com.sgr792.gwo.client.sight;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Matrix helper shared by every module render path for the flip-to-side bone subtree. */
public final class HybridSightBoneTransform {
    private HybridSightBoneTransform() {
    }

    public static Matrix4f rotateAroundPivot(Matrix4f pivot, Matrix4f base,
                                             String axis, float radians) {
        if (pivot == null || base == null || Math.abs(radians) <= 1.0E-6F) {
            return base == null ? new Matrix4f() : new Matrix4f(base);
        }
        Quaternionf rotation = switch (axis == null ? "+x" : axis) {
            case "-x" -> new Quaternionf().rotationX(-radians);
            case "+y" -> new Quaternionf().rotationY(radians);
            case "-y" -> new Quaternionf().rotationY(-radians);
            case "+z" -> new Quaternionf().rotationZ(radians);
            case "-z" -> new Quaternionf().rotationZ(-radians);
            default -> new Quaternionf().rotationX(radians);
        };
        Matrix4f inversePivot = new Matrix4f(pivot);
        if (Math.abs(inversePivot.determinant()) <= 1.0E-8F) return new Matrix4f(base);
        inversePivot.invert();
        return new Matrix4f(pivot).rotate(rotation).mul(inversePivot).mul(base);
    }
}
