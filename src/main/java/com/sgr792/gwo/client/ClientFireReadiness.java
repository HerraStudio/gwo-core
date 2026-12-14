package com.sgr792.gwo.client;

/** Admission decisions shared by the scheduled fire path and its behavior tests. */
final class ClientFireReadiness {
    private ClientFireReadiness() {}

    enum Decision { WAIT, STOP, FIRE }

    static Decision action(boolean meleeActive, boolean reloadStopping, boolean cycleRequired,
                           boolean hasDefinition, boolean actionBlocksShoot, boolean triggerHeld) {
        if (meleeActive) return Decision.STOP;
        if (reloadStopping || cycleRequired) return Decision.WAIT;
        if (!hasDefinition) return Decision.STOP;
        if (actionBlocksShoot) return triggerHeld ? Decision.WAIT : Decision.STOP;
        return Decision.FIRE;
    }

    static Decision pose(float sprintProgress, float equipProgress) {
        return sprintBlocksFire(sprintProgress) || equipProgress < 0.999F ? Decision.WAIT : Decision.FIRE;
    }

    static boolean sprintBlocksFire(float progress) { return progress > 0.08F; }
}
