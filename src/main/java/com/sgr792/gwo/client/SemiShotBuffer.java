package com.sgr792.gwo.client;

/** At most one early click; never a queue of shots and never a held-trigger repeat. */
final class SemiShotBuffer {
    private String identity = "";

    boolean offer(String gunIdentity, long remainingMs) {
        if (gunIdentity == null || gunIdentity.isBlank() || remainingMs <= 0 || remainingMs > 100) return false;
        identity = gunIdentity;
        return true;
    }

    boolean pending() { return !identity.isEmpty(); }
    boolean matches(String gunIdentity) { return identity.equals(gunIdentity); }
    void clear() { identity = ""; }
}
