package com.sgr792.gwo.client.animation;

/**
 * Converts the vanilla sprint state plus the held sprint key into a stable two-level sprint mode.
 * A tap starts normal sprint; only a continuous hold commits super sprint.
 */
final class SuperSprintInputState {
    static final int HOLD_TICKS = 4;

    enum Mode {
        NONE,
        NORMAL,
        SUPER
    }

    private int heldTicks;

    Mode update(boolean sprinting, boolean sprintKeyDown, boolean superSprintSupported) {
        if (!sprinting) {
            heldTicks = 0;
            return Mode.NONE;
        }
        if (!sprintKeyDown || !superSprintSupported) {
            heldTicks = 0;
            return Mode.NORMAL;
        }
        heldTicks = Math.min(HOLD_TICKS, heldTicks + 1);
        return heldTicks >= HOLD_TICKS ? Mode.SUPER : Mode.NORMAL;
    }

    void clear() {
        heldTicks = 0;
    }
}
