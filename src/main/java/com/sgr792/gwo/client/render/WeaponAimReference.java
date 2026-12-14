package com.sgr792.gwo.client.render;

import com.sgr792.gwo.modular.IGunModule;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Builds a stable first-person aim frame from the weapon model's reference markers. */
public final class WeaponAimReference {
    private static final float MIN_AXIS_LENGTH_SQUARED = 1.0E-8F;

    private WeaponAimReference() {
    }

    public static float ironSightDepth(float offset, float aim, String sightId, String reticleNode) {
        return sightDepth(offset, 0.0F, aim, sightId, reticleNode);
    }

    /** Signed distance away from the eye in view-space blocks during ordinary ADS. */
    public static float sightDepth(float ironOffset, float opticOffset, float aim, String sightId, String reticleNode) {
        boolean hasOptic = sightId != null && !sightId.isBlank()
                && !IGunModule.NONE.equalsIgnoreCase(sightId) && !"none".equalsIgnoreCase(sightId);
        float offset = hasOptic || (reticleNode != null && !reticleNode.isBlank()) ? opticOffset : ironOffset;
        return offset * (aim * aim * (3.0F - 2.0F * aim));
    }

    /**
     * Uses {@code align -> focus} as the weapon's forward axis while retaining the authored roll
     * from the reticle (or camera anchor when no sight is installed). Position is still owned by
     * the reticle/align marker, so this does not replace tag_ads or change authored eye relief.
     */
    public static Matrix4f alignmentTarget(Matrix4f cameraAnchor, Matrix4f reticle,
                                           Matrix4f align, Matrix4f focus) {
        if (cameraAnchor == null || align == null || focus == null) return null;
        Vector3f cameraPosition = cameraAnchor.getTranslation(new Vector3f());
        Vector3f alignPosition = align.getTranslation(new Vector3f());
        Vector3f focusPosition = focus.getTranslation(new Vector3f());
        Vector3f forward = new Vector3f(focusPosition).sub(alignPosition);
        if (!finite(forward) || forward.lengthSquared() <= MIN_AXIS_LENGTH_SQUARED) return null;
        forward.normalize();

        Matrix4f rollSource = reticle == null ? align : reticle;
        Vector3f up = rollSource.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F));
        if (!orthogonalize(up, forward)) {
            up.set(0.0F, 0.0F, 1.0F);
            if (!orthogonalize(up, forward)) {
                up.set(0.0F, 1.0F, 0.0F);
                if (!orthogonalize(up, forward)) return null;
            }
        }
        Vector3f left = new Vector3f(up).cross(forward).normalize();
        up.set(forward).cross(left).normalize();

        Matrix3f basis = new Matrix3f();
        basis.setColumn(0, forward);
        basis.setColumn(1, left);
        basis.setColumn(2, up);
        Quaternionf rotation = basis.getNormalizedRotation(new Quaternionf());

        Vector3f screenMarker = reticle == null
                ? alignPosition
                : reticle.getTranslation(new Vector3f());
        Vector3f position = new Vector3f(cameraPosition.x, screenMarker.y, screenMarker.z);
        return new Matrix4f().translationRotate(position, rotation);
    }

    private static boolean orthogonalize(Vector3f candidate, Vector3f forward) {
        if (!finite(candidate)) return false;
        candidate.sub(new Vector3f(forward).mul(candidate.dot(forward)));
        if (candidate.lengthSquared() <= MIN_AXIS_LENGTH_SQUARED) return false;
        candidate.normalize();
        return true;
    }

    private static boolean finite(Vector3f value) {
        return Float.isFinite(value.x) && Float.isFinite(value.y) && Float.isFinite(value.z);
    }
}
