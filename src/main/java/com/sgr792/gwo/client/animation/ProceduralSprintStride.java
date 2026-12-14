package com.sgr792.gwo.client.animation;

/** Runs the procedural bob at the player's ground cadence and carries it through a jump. */
final class ProceduralSprintStride {
    private static final double TICK = .05;
    private final AirborneSprintStride clock;
    private int ticks;
    private boolean grounded;
    private double phase, travel;
    private float cadence, anchorPhase, previousBob, bob;

    ProceduralSprintStride(boolean grounded, float step, float bob) {
        this.grounded = grounded;
        clock = new AirborneSprintStride(grounded);
        cadence = (float) (step / TICK);
        this.previousBob = this.bob = bob;
    }

    void tick(boolean onGround, float groundStep, float groundBob) {
        double next = clock.travelTime(++ticks * TICK, onGround);
        phase += (next - travel) * cadence;
        travel = next;
        if (grounded && !onGround && clock.anchorWeight() == 0) anchorPhase = (float) phase;
        grounded = onGround;
        previousBob = bob;
        if (grounded) {
            cadence = (float) (groundStep / TICK);
            bob = groundBob;
        }
    }

    float sample(float partialTick) {
        double next = clock.travelTime((ticks + (double) partialTick) * TICK, grounded);
        return (float) (phase + (next - travel) * cadence);
    }

    float anchorPhase() { return anchorPhase; }
    float anchorWeight() { return clock.anchorWeight(); }
    float bob(float partialTick) { return previousBob + partialTick * (bob - previousBob); }
}
