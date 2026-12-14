package com.sgr792.gwo.client.render;

import java.util.HashMap;
import java.util.Map;
import org.joml.Matrix4f;

/**
 * Stores the sight-to-view relationship outside the animated pose. The view marker may continue
 * following authored animation, but a moving reticle marker can no longer drag the entire weapon.
 */
public final class SightCalibrationPose {
    private final Map<String, Correction> corrections = new HashMap<>();

    public Matrix4f alignedView(String key, Matrix4f animatedView, Matrix4f desiredView,
                                boolean captureCalibration, boolean allowProvisionalCalibration) {
        String normalized = key == null ? "" : key;
        Correction stored = corrections.get(normalized);
        if (stored == null && !captureCalibration && !allowProvisionalCalibration) {
            // Before the first stable full-ADS frame, follow the live optical axis. Caching the
            // hip-fire relationship here would become invalid once tag_ads reaches its endpoint.
            return new Matrix4f(desiredView);
        }
        if (stored == null || captureCalibration && (!stored.stable() || stored.authoredFallback())) {
            Matrix4f correction = new Matrix4f(animatedView).invert().mul(desiredView);
            stored = new Correction(correction, captureCalibration, false);
            corrections.put(normalized, stored);
        }
        return new Matrix4f(animatedView).mul(stored.matrix());
    }

    public void invalidate(String key) {
        corrections.remove(key == null ? "" : key);
    }

    public void clear() {
        corrections.clear();
    }

    public boolean hasStable(String key) {
        Correction correction = corrections.get(key == null ? "" : key);
        return correction != null && correction.stable();
    }

    /** The complete, action-free pose owns calibration even when first used during firing. */
    public void captureCompleteReference(String key, Matrix4f referenceView, Matrix4f referenceTarget) {
        if (hasStable(key) || referenceView == null || referenceTarget == null) return;
        corrections.put(key == null ? "" : key,
                new Correction(new Matrix4f(referenceView).invert().mul(referenceTarget), true, false));
    }

    /** Only isolated authored reference poses may be passed here, never a live action frame. */
    public void captureAuthored(String key, Matrix4f referenceView, Matrix4f referenceTarget) {
        if (hasStable(key) || referenceView == null || referenceTarget == null) return;
        corrections.put(key == null ? "" : key,
                new Correction(new Matrix4f(referenceView).invert().mul(referenceTarget), true, true));
    }

    /**
     * Cold-start side aim has no calibration from the complete ADS pose. A single-clip
     * reference must not become permanent: it omits the other authored pose layers.
     * Follow the live axis on quiet frames and capture only after the cant has settled.
     * Action frames still use the isolated reference, never becoming calibration input.
     */
    public Matrix4f alignedHandoffView(String key, Matrix4f animatedView,
                                      Matrix4f liveTarget, float cantedProgress, boolean stablePose) {
        Correction stored = corrections.get(key == null ? "" : key);
        if (stablePose && (stored == null || !stored.stable() || stored.authoredFallback())) {
            if (cantedProgress <= 0.0001F) {
                return alignedView(key, animatedView, liveTarget, true, false);
            }
            return new Matrix4f(liveTarget);
        }
        return alignedHandoffView(key, animatedView, liveTarget, cantedProgress);
    }

    /** ADS ownership can persist, but live reticle locking ends with the cant transition. */
    public Matrix4f alignedHandoffView(String key, Matrix4f animatedView,
                                       Matrix4f liveTarget, float cantedProgress) {
        if (!hasStable(key)) return new Matrix4f(liveTarget);
        Matrix4f aligned = alignedView(key, animatedView, liveTarget, false, false);
        float t = 1.0F - Math.clamp(cantedProgress, 0.0F, 1.0F);
        t = t * t * (3.0F - 2.0F * t);
        if (t <= 0) return new Matrix4f(liveTarget);
        if (t >= 1) return aligned;
        var position = liveTarget.getTranslation(new org.joml.Vector3f())
                .lerp(aligned.getTranslation(new org.joml.Vector3f()), t);
        var rotation = liveTarget.getUnnormalizedRotation(new org.joml.Quaternionf()).normalize()
                .slerp(aligned.getUnnormalizedRotation(new org.joml.Quaternionf()).normalize(), t);
        return new Matrix4f().translationRotate(position, rotation);
    }

    public boolean isProvisional(String key) {
        Correction correction = corrections.get(key == null ? "" : key);
        return correction != null && !correction.stable();
    }

    private record Correction(Matrix4f matrix, boolean stable, boolean authoredFallback) {}
}
