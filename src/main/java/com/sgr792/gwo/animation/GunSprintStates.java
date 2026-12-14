package com.sgr792.gwo.animation;

import com.sgr792.gwo.content.GunDefinition;

/** Shared sprint animation names and capability checks used by both logical sides. */
public final class GunSprintStates {
    public static final String SPRINT = "sprint";
    public static final String SPRINT_IN = "sprint_in";
    public static final String SPRINT_LOOP = "sprint_loop";
    public static final String SPRINT_OUT = "sprint_out";
    public static final String SUPER_SPRINT_IN = "super_sprint_in";
    public static final String SUPER_SPRINT_LOOP = "super_sprint_loop";
    public static final String SUPER_SPRINT_OUT = "super_sprint_out";
    public static final String SPRINT_TO_SUPER = "sprint_to_super_sprint";
    public static final String SUPER_TO_SPRINT = "super_sprint_to_sprint";

    private GunSprintStates() {
    }

    /** Optional authored transitions; existing packs keep their current fallback. */
    public static String modeTransition(GunDefinition definition, boolean toSuper) {
        if (definition == null || definition.animationController() == null) return "";
        String state = toSuper ? SPRINT_TO_SUPER : SUPER_TO_SPRINT;
        var channel = definition.animationController().channel(state);
        return channel != null && !channel.loop() && !channel.clip().isBlank() ? state : "";
    }

    public static boolean supportsSuperSprint(GunDefinition definition) {
        if (definition == null || definition.animationController() == null) return false;
        GunDefinition.AnimationController controller = definition.animationController();
        return controller.channel(SUPER_SPRINT_IN) != null
                && controller.channel(definition.animationMachine().phaseState("sprint", "super_loop", SUPER_SPRINT_LOOP)) != null
                && controller.channel(SUPER_SPRINT_OUT) != null;
    }
}
