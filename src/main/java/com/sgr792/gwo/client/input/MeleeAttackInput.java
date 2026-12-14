package com.sgr792.gwo.client.input;

/** One attack intent per tick; simultaneous fresh presses prefer primary. */
public final class MeleeAttackInput {
    private MeleeAttackInput() {}

    public static String action(boolean primaryDown, boolean primaryWasDown,
                                boolean secondaryDown, boolean secondaryWasDown,
                                boolean hasSecondary) {
        if (primaryDown && !primaryWasDown) return "melee";
        if (secondaryDown && !secondaryWasDown) return hasSecondary ? "melee_heavy" : "melee";
        return null;
    }
}
