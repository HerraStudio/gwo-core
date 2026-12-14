package com.sgr792.gwo.client.input;

/** Physical input and ADS intent are separate from animation/task permission. */
public final class AimInputState {
    private String identity = "";
    private boolean down, sprintDown, toggled, requested, toggleMode;

    public boolean update(String weapon, boolean eligible, boolean pressed, boolean clicked,
                          boolean sprint, boolean toggle) {
        boolean changed = !java.util.Objects.equals(identity, weapon) || toggleMode != toggle;
        if (changed || !eligible) toggled = false;
        boolean edge = !down && (pressed || clicked);
        if (eligible && toggle) {
            // A held key across a weapon/menu transition must never become a new click.
            if (edge) toggled = !toggled;
            if (sprint && !sprintDown && !edge) toggled = false;
        }
        requested = eligible && (toggle ? toggled : pressed);
        identity = weapon;
        down = pressed;
        sprintDown = sprint;
        toggleMode = toggle;
        return requested;
    }

    public boolean requested() { return requested; }
    public void cancelToggle() { toggled = false; if (toggleMode) requested = false; }
    public void clear() { identity = ""; toggled = requested = false; }
}
