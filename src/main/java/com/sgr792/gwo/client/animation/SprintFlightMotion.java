package com.sgr792.gwo.client.animation;

/** Tick-driven, bounded one-shot impulses. Render sampling never advances the state. */
public final class SprintFlightMotion {
    private static final float TICK_SECONDS = 0.05F;
    private static final float TAKEOFF_SECONDS = 0.22F;
    private static final float LANDING_SECONDS = 0.30F;
    private boolean initialized;
    private boolean grounded;
    private boolean sprintFlight;
    private float fallSpeed;
    private float takeoffAge = 1.0F;
    private float landingAge = 1.0F;
    private float takeoffStrength;
    private float landingStrength;

    public void tick(boolean onGround, float verticalSpeed, float sprintWeight, boolean enabled) {
        if (!enabled) { clear(); return; }
        takeoffAge += TICK_SECONDS;
        landingAge += TICK_SECONDS;
        if (!initialized) {
            initialized = true;
            grounded = onGround;
            return;
        }
        if (grounded && !onGround) {
            sprintFlight = sprintWeight > 0.001F;
            fallSpeed = 0.0F;
            // Walking off an edge should not invent an upward jump impulse.
            if (sprintFlight && verticalSpeed > 0.05F) {
                takeoffAge = 0.0F;
                takeoffStrength = clamp(sprintWeight);
            }
        } else if (!grounded && onGround) {
            if (sprintFlight && fallSpeed > 0.05F) {
                landingAge = 0.0F;
                landingStrength = clamp(0.35F + fallSpeed / 0.8F);
            }
            sprintFlight = false;
            fallSpeed = 0.0F;
        }
        if (!onGround) fallSpeed = Math.max(fallSpeed, Math.max(0.0F, -verticalSpeed));
        grounded = onGround;
    }

    public float verticalOffset(float partialTick) {
        return -0.012F * takeoff(partialTick) - 0.020F * landing(partialTick);
    }

    public float pitchOffset(float partialTick) {
        return 0.012F * takeoff(partialTick) + 0.021F * landing(partialTick);
    }

    /** Suppress the generic vertical spring while this sprint flight owns that motion. */
    public boolean ownsVerticalMotion() {
        return sprintFlight || takeoffAge < TAKEOFF_SECONDS || landingAge < LANDING_SECONDS;
    }

    private float takeoff(float partialTick) {
        return takeoffStrength * pulse(takeoffAge + clamp(partialTick) * TICK_SECONDS, TAKEOFF_SECONDS);
    }

    private float landing(float partialTick) {
        return landingStrength * pulse(landingAge + clamp(partialTick) * TICK_SECONDS, LANDING_SECONDS);
    }

    private static float pulse(float age, float duration) {
        if (age <= 0.0F || age >= duration) return 0.0F;
        float sine = (float) Math.sin(Math.PI * age / duration);
        return sine * sine;
    }

    private static float clamp(float value) { return Math.clamp(value, 0.0F, 1.0F); }

    public void clear() {
        initialized = grounded = sprintFlight = false;
        fallSpeed = takeoffStrength = landingStrength = 0.0F;
        takeoffAge = landingAge = 1.0F;
    }
}
