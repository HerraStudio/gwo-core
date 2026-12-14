package com.sgr792.gwo.client;

/** Tracks camera-mode transitions so view-local effects never cross view spaces. */
final class FirstPersonFxViewGate {
    private boolean initialized;
    private boolean firstPerson;

    boolean update(boolean currentFirstPerson) {
        if (!initialized) {
            initialized = true;
            firstPerson = currentFirstPerson;
            return false;
        }
        if (firstPerson == currentFirstPerson) return false;
        firstPerson = currentFirstPerson;
        return true;
    }

    void reset() {
        initialized = false;
        firstPerson = false;
    }
}
