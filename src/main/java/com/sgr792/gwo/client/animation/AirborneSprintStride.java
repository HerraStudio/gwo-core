package com.sgr792.gwo.client.animation;

/** Visual sampling of one sprint loop. Action commands retain their original clock. */
public final class AirborneSprintStride {
    private static final double TAKEOFF = .12;
    private static final double LANDING = .18;
    private static final double AIR_SPEED = .25;
    private static final double AIR_SWING = 1.0 / 3.0;

    private boolean grounded;
    private double edgeTime;
    private double edgeTravel;
    private double edgeAmount;
    private double amount;
    private double anchorTravel;
    private float anchor;
    private float lastNativePhase;
    private double nativeCycles;

    public AirborneSprintStride(boolean groundedAtStart) {
        grounded = groundedAtStart;
    }

    /** Native command time wraps at the clip boundary. Keep the visual ramp continuous there. */
    public float sampleNative(float commandPhase, float length, float speed, boolean onGround) {
        if (commandPhase < lastNativePhase) nativeCycles += length;
        lastNativePhase = commandPhase;
        return sample((nativeCycles + commandPhase) / speed, length, speed, onGround);
    }

    public float sample(double seconds, float length, float speed, boolean onGround) {
        double travel = travelTime(seconds, onGround);
        anchor = (float) (anchorTravel * speed % length);
        return (float) (travel * speed % length);
    }

    /** Effective movement time, shared with the distance-driven procedural gait. */
    double travelTime(double seconds, boolean onGround) {
        double age = Math.max(0, seconds - edgeTime);
        double duration = grounded ? LANDING : TAKEOFF;
        double target = grounded ? 0 : 1;
        double u = Math.min(1, age / duration);
        amount = edgeAmount + (target - edgeAmount) * u * u * (3 - 2 * u);
        // Integral of the smoothstep envelope, including the constant-speed part after the ramp.
        double integral = duration * u * u * u * (1 - .5 * u) + Math.max(0, age - duration);
        double travel = edgeTravel + age - (1 - AIR_SPEED)
                * (edgeAmount * age + (target - edgeAmount) * integral);
        if (onGround != grounded) {
            // During a quick second jump the previous anchor is still contributing to the pose.
            if (!onGround && amount == 0) anchorTravel = travel;
            edgeTime = seconds;
            edgeTravel = travel;
            edgeAmount = amount;
            grounded = onGround;
        }
        return travel;
    }

    public float anchor() { return anchor; }
    public float anchorWeight() { return (float) (amount * (1 - AIR_SWING)); }
}
