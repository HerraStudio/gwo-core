package com.sgr792.gwo.client.render;

import com.sgr792.gwo.animation.FireAnimationStates;
import com.sgr792.gwo.client.animation.GunAnimationHandler;

/** Decides when the sight-to-view relationship can be captured without baking action motion. */
public final class SightCalibrationGate {
    private SightCalibrationGate() {
    }

    public static boolean canCapture(float aimProgress, String activeState,
                                     float activeProgress, float sprintProgress) {
        if (aimProgress < 0.999F || sprintProgress > 0.001F) {
            return false;
        }
        if (activeState == null || activeState.isBlank()) {
            return true;
        }
        // aim_in deliberately remains on its authored endpoint while ADS is held. That retained
        // endpoint is the stable aim pose, not an active transition that should block capture.
        return GunAnimationHandler.AIM_IN.equals(activeState) && activeProgress >= 0.999F;
    }

    /**
     * A full-ADS finite action may establish a temporary relationship until an idle frame can
     * capture the stable one. ADS transition clips are excluded: calibrating just before their
     * endpoint and replacing it a frame later causes a visible one-frame weapon jump.
     */
    public static boolean canUseProvisional(float aimProgress, String activeState, float sprintProgress) {
        if (aimProgress < 0.999F || sprintProgress > 0.001F
                || activeState == null || activeState.isBlank()) {
            return false;
        }
        return !GunAnimationHandler.AIM_IN.equals(activeState)
                && !GunAnimationHandler.AIM_OUT.equals(activeState)
                && !GunAnimationHandler.AIM_DOWN_SETTLE.equals(activeState)
                // A hip-fire selector clip can overlap aim_in because both are intentionally
                // allowed to run. Capturing its moving full-body pose as an ADS relationship
                // leaves the weapon aligned to an obsolete switch frame until stable ADS can
                // replace it. Follow the live optical target during selector switches instead.
                && !isFireModeSwitch(activeState);
    }

    /**
     * Smoothly releases a provisional correction into the stable ADS endpoint.
     * Module animation overrides keep the base action in {@code logicalState} while changing
     * the actual clip name, so both identifiers must be considered. A queued segment is not a
     * terminal tail: releasing at the end of {@code fire} and restoring the correction when
     * {@code fire_settle} starts would introduce a second wobble.
     */
    public static float provisionalReleaseWeight(String activeState, String logicalState,
                                                 float activeProgress, boolean hasQueuedSegment) {
        boolean reload = isReload(logicalState) || isReload(activeState);
        boolean recoil = FireAnimationStates.isFireAction(logicalState)
                || FireAnimationStates.isFireAction(activeState);
        if (!reload && (!recoil || hasQueuedSegment)) return 0.0F;
        float linear = Math.clamp((activeProgress - 0.9F) / 0.1F, 0.0F, 1.0F);
        return linear * linear * (3.0F - 2.0F * linear);
    }

    private static boolean isReload(String activeState) {
        return com.sgr792.gwo.animation.WeaponAnimationNames.isReload(activeState);
    }

    private static boolean isFireModeSwitch(String activeState) {
        return switch (activeState) {
            case GunAnimationHandler.SWITCH_FIRE_MODE,
                    GunAnimationHandler.AIM_SWITCH_FIRE_MODE,
                    GunAnimationHandler.SWITCH_TO_SEMI,
                    GunAnimationHandler.SWITCH_TO_BURST,
                    GunAnimationHandler.SWITCH_TO_AUTO,
                    GunAnimationHandler.SWITCH_TO_CHARGE,
                    GunAnimationHandler.AIM_SWITCH_TO_SEMI,
                    GunAnimationHandler.AIM_SWITCH_TO_BURST,
                    GunAnimationHandler.AIM_SWITCH_TO_AUTO,
                    GunAnimationHandler.AIM_SWITCH_TO_CHARGE,
                    GunAnimationHandler.SELECT_FIRE_EMPTY,
                    GunAnimationHandler.AIM_SELECT_FIRE_EMPTY -> true;
            default -> false;
        };
    }
}
