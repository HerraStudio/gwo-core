package com.sgr792.gwo.client.runtime;

/** Every atomic runtime reset has an explicit cause for diagnostics and regression tests. */
public enum ResetReason {
    WORLD_JOIN,
    WORLD_LEAVE,
    WEAPON_CHANGED,
    PLAYER_DIED,
    CONTENT_RELOAD,
    NETWORK_REJECTED,
    MANUAL
}
