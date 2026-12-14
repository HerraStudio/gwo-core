package com.sgr792.gwo.client;

final class AimTransitionLifecycle {
    private AimTransitionLifecycle() {
    }

    static boolean shouldDispatch(boolean aiming, boolean wasAiming, boolean transitionMissing,
                                  boolean transientActionEnded, boolean persistentAimHold) {
        return aiming != wasAiming
                || (aiming && !persistentAimHold && (transitionMissing || transientActionEnded));
    }

    static boolean directCantedHandoff(boolean wasOpticAiming,
                                       boolean wasCantedAiming,
                                       boolean opticAiming,
                                       boolean cantedRequested) {
        return wasOpticAiming && cantedRequested && !opticAiming
                || wasCantedAiming && opticAiming;
    }

    static boolean ownsProgrammaticCantedHandoff(boolean opticAiming,
                                                  boolean directCantedHandoff,
                                                  boolean programmaticOpticAdsDepth) {
        return directCantedHandoff || opticAiming && programmaticOpticAdsDepth;
    }

    static boolean usesIndependentCantedAdsBase(boolean cantedPoseLifecycle,
                                                 boolean opticAiming) {
        return cantedPoseLifecycle && !opticAiming;
    }

    static boolean usesLiveCantedCalibrationTarget(boolean cantedAdsBase,
                                                    boolean springSettled) {
        return cantedAdsBase && !springSettled;
    }

    /**
     * Structural animation changes are the authoritative action-lifecycle signal. The boolean
     * edge remains useful for immediate recovery, while the generation check catches resource
     * reloads, shader-backend rebuilds and any tick where that edge was not observed.
     */
    static boolean shouldInvalidateDynamicPose(boolean transientActionEnded,
                                               boolean animationStructureChanged,
                                               boolean transientActionActive) {
        return transientActionEnded
                || (animationStructureChanged && !transientActionActive);
    }
}
