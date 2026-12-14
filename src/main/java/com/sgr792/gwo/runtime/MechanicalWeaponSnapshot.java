package com.sgr792.gwo.runtime;

/** Server-authoritative weapon mechanics only; presentation layers never cross the network. */
public record MechanicalWeaponSnapshot(
        int ammo,
        int capacity,
        String loadedAmmoId,
        String selectedAmmoId,
        int fireModeOrdinal,
        int modifyId,
        boolean chamberLoaded,
        boolean cycleRequired,
        long cycleReadyRemainingMs) {
    public MechanicalWeaponSnapshot {
        ammo = Math.max(-1, ammo);
        capacity = Math.max(0, capacity);
        loadedAmmoId = loadedAmmoId == null ? "" : loadedAmmoId;
        selectedAmmoId = selectedAmmoId == null ? "" : selectedAmmoId;
        fireModeOrdinal = Math.max(0, fireModeOrdinal);
        modifyId = Math.max(0, modifyId);
        cycleReadyRemainingMs = Math.max(0L, cycleReadyRemainingMs);
    }
}
