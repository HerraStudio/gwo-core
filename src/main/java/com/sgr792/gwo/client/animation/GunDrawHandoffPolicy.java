package com.sgr792.gwo.client.animation;

import java.util.Objects;

/** Pure transition policy shared by the client handler and its regression tests. */
final class GunDrawHandoffPolicy {
    private GunDrawHandoffPolicy() {
    }

    static Action decide(boolean waitingForFirstRender,
                         boolean holstering,
                         boolean previousIsGwo,
                         boolean currentIsGwo,
                         boolean gwoSelectionChanged) {
        if (waitingForFirstRender) {
            if (!currentIsGwo) {
                return Action.RELEASE_TO_EXTERNAL;
            }
            return gwoSelectionChanged ? Action.WAIT_FOR_FIRST_RENDER : Action.NONE;
        }
        if (holstering && currentIsGwo && gwoSelectionChanged) {
            return Action.RETARGET_HOLSTER;
        }
        if (!previousIsGwo && currentIsGwo) {
            return Action.WAIT_FOR_FIRST_RENDER;
        }
        if (previousIsGwo && !currentIsGwo) {
            return Action.RELEASE_TO_EXTERNAL;
        }
        if (previousIsGwo && gwoSelectionChanged) {
            return Action.HOLSTER_TO_GWO;
        }
        return Action.NONE;
    }

    static boolean canCommitDeferredHandoff(boolean holsterPoseComplete,
                                             boolean holsterTaskActive) {
        return holsterPoseComplete && !holsterTaskActive;
    }

    static boolean canFinishHolsterPose(boolean holsterPoseComplete,
                                        boolean holsterTaskActive) {
        return holsterPoseComplete && !holsterTaskActive;
    }

    static boolean shouldWaitForFirstRenderableDraw(boolean drawPlanAvailable,
                                                     boolean hasAuthoredDraw) {
        return !drawPlanAvailable || hasAuthoredDraw;
    }

    static boolean outgoingOwnsRender(boolean holstering, boolean outgoingStackIsGwo) {
        return holstering && outgoingStackIsGwo;
    }

    static boolean gunInstanceChanged(String previousContent, String currentContent,
                                      String previousIdentity, String currentIdentity) {
        return !Objects.equals(previousContent, currentContent)
                || !Objects.equals(previousIdentity, currentIdentity);
    }

    enum Action {
        NONE,
        WAIT_FOR_FIRST_RENDER,
        RELEASE_TO_EXTERNAL,
        HOLSTER_TO_GWO,
        RETARGET_HOLSTER
    }
}
