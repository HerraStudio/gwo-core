package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.content.GunDefinition;
import java.util.Objects;

/**
 * Frame-rate independent first-person weapon lag with a radial neutral zone.
 * View deltas move a bounded free-aim target. The rendered weapon follows that
 * target through a second-order spring, preventing camera input from becoming
 * a same-frame model snap. Input sensitivity is highest near the centre and
 * progressively resisted at the edge. The target returns only as far as the
 * radial neutral zone, so the centre does not feel magnetically locked.
 */
final class WeaponSwayController {
    private static final float MAX_DELTA_SECONDS = 0.05F;
    private static final float RESET_DELTA_SECONDS = 0.10F;
    private static final float MAX_SUBSTEP_SECONDS = 1.0F / 240.0F;
    private static final float ROTATION_RESPONSE_SPEED = 4.0F;
    private static final float TARGET_RETURN_DAMPING_SCALE = 0.8F;
    private static final float PITCH_INPUT_RATIO = 0.82F;
    private static final float DEPTH_LOCATION_RATIO = 0.12F;
    /**
     * Rotation is the primary motion. Translation only supplies a small amount
     * of inertia; otherwise the complete viewmodel slides sideways as one rigid
     * piece and hides the muzzle/tail counter-motion produced by the pivot.
     */
    private static final float LATERAL_LOCATION_RATIO = 0.16F;
    /** Converts content input_gain into a fraction of the camera delta. */
    private static final float INPUT_DELTA_SCALE = 0.04F;

    private String weaponIdentity;
    private boolean hasViewSample;
    private float previousYawDegrees;
    private float previousPitchDegrees;

    private float pitchOffset;
    private float yawOffset;
    private float pitchVelocity;
    private float yawVelocity;
    private float targetPitch;
    private float targetYaw;

    private float locationX;
    private float locationY;
    private float locationZ;
    private float locationVelocityX;
    private float locationVelocityY;
    private float locationVelocityZ;
    private float rollOffset;

    void update(float deltaSeconds, float yawDegrees, float pitchDegrees,
                float aimingProgress, GunDefinition.WeaponSwaySettings settings,
                String identity) {
        if (settings == null || !settings.enabled() || identity == null || identity.isBlank()) {
            reset();
            return;
        }
        if (!Objects.equals(weaponIdentity, identity)) {
            reset();
            weaponIdentity = identity;
        }
        if (!hasViewSample) {
            captureView(yawDegrees, pitchDegrees);
            return;
        }

        float yawDelta = wrapDegrees(yawDegrees - previousYawDegrees);
        float pitchDelta = pitchDegrees - previousPitchDegrees;
        captureView(yawDegrees, pitchDegrees);

        if (!Float.isFinite(deltaSeconds) || deltaSeconds <= 0.0F) return;
        if (deltaSeconds > RESET_DELTA_SECONDS
                || Math.abs(yawDelta) > 45.0F || Math.abs(pitchDelta) > 45.0F) {
            resetDynamics();
            return;
        }

        float dt = Math.min(deltaSeconds, MAX_DELTA_SECONDS);
        GunDefinition.WeaponSwayProfile profile = settings.profile(aimingProgress);
        int steps = Math.max(1, (int) Math.ceil(dt / MAX_SUBSTEP_SECONDS));
        float step = dt / steps;
        float maxAngle = (float) Math.toRadians(profile.maxAngleDegrees());
        float deadzone = Math.min(maxAngle, (float) Math.toRadians(profile.deadzoneDegrees()));
        float returnDecay = (float) Math.exp(-Math.max(0.5F,
                profile.damping() * TARGET_RETURN_DAMPING_SCALE) * step);
        float pitchPerStep = (float) Math.toRadians(pitchDelta) / steps;
        float yawPerStep = (float) Math.toRadians(yawDelta) / steps;
        for (int i = 0; i < steps; i++) {
            applyViewDelta(pitchPerStep, yawPerStep, profile, maxAngle);
            recoverTarget(deadzone, returnDecay);
            integrateRotation(step * ROTATION_RESPONSE_SPEED, profile, maxAngle);
            integrateLocation(step, profile);
        }
        rollOffset = yawOffset * profile.rollGain();
    }

    private void applyViewDelta(float pitchDelta, float yawDelta,
                                GunDefinition.WeaponSwayProfile profile, float maxAngle) {
        float radius = length(targetPitch, targetYaw);
        float edgeRatio = maxAngle <= 1.0E-6F ? 0.0F : clamp(radius / maxAngle, 0.0F, 1.0F);
        float inputResistance = 1.0F
                / (1.0F + profile.edgeDamping() * edgeRatio * edgeRatio);
        float inputScale = profile.inputGain() * INPUT_DELTA_SCALE * inputResistance;
        // Minecraft look angles increase right/down. With the muzzle along view-space
        // -Z, positive rotation about Y points left and positive rotation about X points up.
        if (inputScale > 0.0F) {
            if (pitchDelta * pitchOffset < 0.0F && pitchVelocity * pitchOffset > 0.0F) {
                pitchVelocity = 0.0F;
            }
            if (yawDelta * yawOffset < 0.0F && yawVelocity * yawOffset > 0.0F) {
                yawVelocity = 0.0F;
            }
            targetPitch = advanceTurnTarget(targetPitch, pitchOffset, pitchDelta, inputScale, PITCH_INPUT_RATIO);
            targetYaw = advanceTurnTarget(targetYaw, yawOffset, yawDelta, inputScale, 1.0F);
        }
        float targetRadius = length(targetPitch, targetYaw);
        if (targetRadius > maxAngle && targetRadius > 1.0E-7F) {
            float scale = maxAngle / targetRadius;
            targetPitch *= scale;
            targetYaw *= scale;
        }
    }

    private static float advanceTurnTarget(float target, float offset, float viewDelta, float gain, float axisRatio) {
        if (viewDelta * offset < 0.0F && viewDelta * target < 0.0F) {
            // On reversal, discard any old target the muzzle never reached. Consume the
            // visible lag at camera speed; only the remaining input builds new lag.
            target = Math.copySign(Math.min(Math.abs(target), Math.abs(offset)), target);
            float unwind = Math.copySign(Math.min(Math.abs(viewDelta), Math.abs(target)), viewDelta);
            target += unwind;
            viewDelta -= unwind;
        }
        return target + viewDelta * gain * axisRatio;
    }

    private void recoverTarget(float deadzone, float returnDecay) {
        float radius = length(targetPitch, targetYaw);
        if (radius <= deadzone || radius <= 1.0E-7F) return;
        float remainingExcess = (radius - deadzone) * returnDecay;
        float scale = (deadzone + remainingExcess) / radius;
        targetPitch *= scale;
        targetYaw *= scale;
    }

    private void integrateRotation(float dt, GunDefinition.WeaponSwayProfile profile, float maxAngle) {
        float radius = length(pitchOffset, yawOffset);
        float edgeRatio = maxAngle <= 1.0E-6F ? 0.0F : clamp(radius / maxAngle, 0.0F, 1.0F);
        float damping = profile.damping()
                + profile.edgeDamping() * edgeRatio * edgeRatio;
        // Implicit spring integration stays stable even at the highest pack damping.
        float springStep = profile.stiffness() * dt;
        float divisor = 1.0F + dt * (damping + springStep);
        pitchVelocity = (pitchVelocity + springStep * (targetPitch - pitchOffset)) / divisor;
        yawVelocity = (yawVelocity + springStep * (targetYaw - yawOffset)) / divisor;
        pitchOffset += pitchVelocity * dt;
        yawOffset += yawVelocity * dt;
        clampRotation(maxAngle);
    }

    private void clampRotation(float maxAngle) {
        float updatedRadius = length(pitchOffset, yawOffset);
        if (updatedRadius > maxAngle && updatedRadius > 1.0E-7F) {
            float nx = pitchOffset / updatedRadius;
            float ny = yawOffset / updatedRadius;
            pitchOffset = nx * maxAngle;
            yawOffset = ny * maxAngle;
            float outwardVelocity = pitchVelocity * nx + yawVelocity * ny;
            if (outwardVelocity > 0.0F) {
                pitchVelocity -= nx * outwardVelocity;
                yawVelocity -= ny * outwardVelocity;
            }
        }
    }

    private void integrateLocation(float dt, GunDefinition.WeaponSwayProfile profile) {
        float targetX = -yawOffset * profile.locationGain() * LATERAL_LOCATION_RATIO;
        float targetY = pitchOffset * profile.locationGain() * LATERAL_LOCATION_RATIO;
        float targetZ = -length(pitchOffset, yawOffset)
                * profile.locationGain() * DEPTH_LOCATION_RATIO;
        float stiffness = profile.stiffness();
        float damping = profile.damping();

        locationVelocityX += ((targetX - locationX) * stiffness
                - locationVelocityX * damping) * dt;
        locationVelocityY += ((targetY - locationY) * stiffness
                - locationVelocityY * damping) * dt;
        locationVelocityZ += ((targetZ - locationZ) * stiffness
                - locationVelocityZ * damping) * dt;
        locationX += locationVelocityX * dt;
        locationY += locationVelocityY * dt;
        locationZ += locationVelocityZ * dt;
    }

    void reset() {
        weaponIdentity = null;
        hasViewSample = false;
        previousYawDegrees = 0.0F;
        previousPitchDegrees = 0.0F;
        resetDynamics();
    }

    private void resetDynamics() {
        pitchOffset = 0.0F;
        yawOffset = 0.0F;
        pitchVelocity = 0.0F;
        yawVelocity = 0.0F;
        targetPitch = 0.0F;
        targetYaw = 0.0F;
        locationX = 0.0F;
        locationY = 0.0F;
        locationZ = 0.0F;
        locationVelocityX = 0.0F;
        locationVelocityY = 0.0F;
        locationVelocityZ = 0.0F;
        rollOffset = 0.0F;
    }

    private void captureView(float yawDegrees, float pitchDegrees) {
        previousYawDegrees = yawDegrees;
        previousPitchDegrees = pitchDegrees;
        hasViewSample = true;
    }

    float pitchOffset() {
        return pitchOffset;
    }

    float yawOffset() {
        return yawOffset;
    }

    float rollOffset() {
        return rollOffset;
    }

    float locationX() {
        return locationX;
    }

    float locationY() {
        return locationY;
    }

    float locationZ() {
        return locationZ;
    }

    float offsetRadius() {
        return length(pitchOffset, yawOffset);
    }

    float targetRadius() {
        return length(targetPitch, targetYaw);
    }

    private static float length(float x, float y) {
        return (float) Math.sqrt(x * x + y * y);
    }

    private static float wrapDegrees(float degrees) {
        float wrapped = degrees % 360.0F;
        if (wrapped >= 180.0F) wrapped -= 360.0F;
        if (wrapped < -180.0F) wrapped += 360.0F;
        return wrapped;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
