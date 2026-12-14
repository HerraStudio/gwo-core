package com.sgr792.gwo.client;

/** Pure generation guard for fire-loop work queued from the 5 ms scheduler. */
final class FireLoopDispatchGate {
    private FireLoopDispatchGate() {
    }

    static boolean stillValid(boolean active, long queuedGeneration, long currentGeneration) {
        return active && queuedGeneration == currentGeneration;
    }

    static boolean matchesIdentity(String boundIdentity, String heldIdentity) {
        return boundIdentity == null || boundIdentity.isBlank()
                || boundIdentity.equals(heldIdentity);
    }
}
