package com.sgr792.gwo.modular;

import com.sgr792.gwo.content.GunDefinition;

/**
 * Reload-path decision shared by the client animation controller and server validator.
 * A completely empty tube weapon loads its first round directly into the chamber; that is
 * distinct from a weapon that still has rounds in the tube but needs a post-shot cycle.
 */
public record PerRoundReloadPath(boolean directChamberLoad, boolean chamberReadyAtStart) {
    public static PerRoundReloadPath resolve(int ammo, boolean chamberLoaded, boolean cycleRequired) {
        return new PerRoundReloadPath(ammo <= 0, chamberLoaded && !cycleRequired);
    }

    public static PerRoundReloadPath resolve(GunDefinition definition, int ammo,
                                             boolean chamberLoaded, boolean cycleRequired) {
        boolean automatic = GunCyclePolicy.automaticPerRoundChamber(definition);
        return resolve(ammo, automatic || chamberLoaded, !automatic && cycleRequired);
    }

    public String initialPhaseKey() {
        return directChamberLoad ? "empty_chamber_start" : "start";
    }

    public String completionPhaseKey() {
        return !directChamberLoad && !chamberReadyAtStart ? "end_rechamber" : "end";
    }

    /** The direct-loaded shell is committed as chambered when the reload sequence finishes. */
    public boolean completesChamberAtEnd() {
        return directChamberLoad;
    }
}
