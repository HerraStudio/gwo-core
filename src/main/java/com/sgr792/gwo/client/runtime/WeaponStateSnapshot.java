package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.runtime.ActionCatalog;
import com.sgr792.gwo.runtime.RuntimeActionPhase;

/** Immutable single source of truth for one finite action plus orthogonal pose state. */
public record WeaponStateSnapshot(
        ActionCatalog action,
        String state,
        RuntimeActionPhase phase,
        String variant,
        int progress,
        long generation,
        int hand,
        boolean aiming,
        boolean sprinting,
        int aimProgress,
        int sprintProgress,
        int altModeProgress,
        int poseProgress,
        int chargeProgress) {

    public WeaponStateSnapshot(ActionCatalog action, String state, RuntimeActionPhase phase,
                               String variant, int progress, long generation, int hand,
                               boolean aiming, boolean sprinting) {
        this(action, state, phase, variant, progress, generation, hand, aiming, sprinting,
                aiming ? 1000 : 0, sprinting ? 1000 : 0, 0, 0, 0);
    }

    public static WeaponStateSnapshot idle(long generation) {
        return new WeaponStateSnapshot(null, "", RuntimeActionPhase.ACTION, "", 0,
                Math.max(0L, generation), 0, false, false, 0, 0, 0, 0, 0);
    }

    public WeaponStateSnapshot {
        state = state == null ? "" : state;
        phase = phase == null ? RuntimeActionPhase.ACTION : phase;
        variant = variant == null || variant.isBlank() ? state : variant;
        progress = Math.clamp(progress, 0, 1000);
        generation = Math.max(0L, generation);
        hand = Math.max(0, hand);
        aimProgress = Math.clamp(aimProgress, 0, 1000);
        sprintProgress = Math.clamp(sprintProgress, 0, 1000);
        altModeProgress = Math.clamp(altModeProgress, 0, 1000);
        poseProgress = Math.clamp(poseProgress, 0, 1000);
        chargeProgress = Math.clamp(chargeProgress, 0, 1000);
    }

    public boolean hasFiniteAction() {
        return action != null && action.finite();
    }

    public String actionId() {
        return action == null ? "" : action.id();
    }

    public float aimWeight() { return aimProgress / 1000.0F; }
    public float sprintWeight() { return sprintProgress / 1000.0F; }
    public float altModeWeight() { return altModeProgress / 1000.0F; }
    public float poseWeight() { return poseProgress / 1000.0F; }
    public float chargeWeight() { return chargeProgress / 1000.0F; }
}
