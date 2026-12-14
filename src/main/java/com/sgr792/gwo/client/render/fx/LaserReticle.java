package com.sgr792.gwo.client.render.fx;

import com.sgr792.gwo.client.runtime.RuntimeBonePoseCache;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Screen point published by the active first-person sight before the laser passes. */
public final class LaserReticle {
    // Five pixels at the emitter plane at 1080p, less on surfaces beyond it.
    private static final double MAX_NEAR_SHIFT_NDC = 5.0D / 540.0D;
    private static final double PARALLAX_FRACTION = 0.10D;
    private static long frame = Long.MIN_VALUE;
    private static float x, y;

    private LaserReticle() {}

    public static void clear() {
        frame = Long.MIN_VALUE;
    }

    public static void capture(float ndcX, float ndcY) {
        if (!(Math.abs(ndcX) <= 1 && Math.abs(ndcY) <= 1)) {
            clear();
            return;
        }
        x = ndcX;
        y = ndcY;
        frame = RuntimeBonePoseCache.frameIndex();
    }

    static float blend(float progress) {
        float t = Math.clamp(progress, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    static Vec3 viewDirection(long currentFrame, float optic, float cant, Matrix4f world,
                              Matrix4f hand, Quaternionf rotation, Vector3f scratch) {
        // Ignore hidden entry poses and stale optics. The side-aim HUD uses screen center.
        float weight = frame == currentFrame ? blend((optic - 0.65F) / 0.35F) * (1 - blend(cant)) : 0;
        // Invert worldToHandView and the hand projection used by the actual draw.
        float sx = hand.m00() * LaserEffectRenderer.projectionScale(world.m00(), hand.m00());
        float sy = hand.m11() * LaserEffectRenderer.projectionScale(world.m11(), hand.m11());
        scratch.set((x * weight + hand.m20()) / sx, (y * weight + hand.m21()) / sy, -1);
        if (!scratch.isFinite()) scratch.set(0, 0, -1);
        scratch.rotate(rotation);
        return new Vec3(scratch.x, scratch.y, scratch.z).normalize();
    }

    /**
     * Offset the depth sample toward the visible emitter. A parallel sample gives
     * less separation on distant surfaces and never carries motion across frames.
     * Keep the actual surface hit for clipping, normals and both stencil passes.
     */
    static Vec3 parallaxOrigin(Vec3 eye, Vec3 emitter, Vec3 view, Matrix4f world, Matrix4f hand) {
        Vec3 offset = emitter.subtract(eye);
        double depth = offset.dot(view);
        if (depth <= 1.0E-5D) return eye;
        Vec3 lateral = offset.subtract(view.scale(depth));
        double sy = Math.abs(hand.m11() * LaserEffectRenderer.projectionScale(world.m11(), hand.m11()));
        if (!Double.isFinite(sy) || sy < 1.0E-6D) return eye;

        // Soft cap in screen-height units. The offset crosses the center continuously.
        double limit = MAX_NEAR_SHIFT_NDC * Math.min(depth, 0.6D) / sy;
        double gain = PARALLAX_FRACTION / Math.sqrt(1.0D
                + PARALLAX_FRACTION * PARALLAX_FRACTION * lateral.lengthSqr() / (limit * limit));
        return eye.add(lateral.scale(gain));
    }

    static Vec3 follow(Vec3 start, Vec3 original, Vec3 target, Vec3 viewDirection, float weight) {
        if (weight <= 0) return original;
        Vec3 toTarget = target.subtract(start);
        // A surface between the eye and emitter must not produce a backwards beam.
        if (toTarget.dot(viewDirection) <= 1.0E-5D) return null;
        Vec3 aligned = toTarget.normalize();
        if (weight >= 1.0F) return aligned;
        return original.lerp(aligned, weight).normalize();
    }
}
