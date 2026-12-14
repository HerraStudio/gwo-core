package com.sgr792.gwo.client.camera;

/** Small visual camera roll. Shots add velocity without resetting angle or animation phase. */
final class CameraRecoilRoll {
    // A short impact (~27 ms), a smaller counter-kick (~92 ms), then rapidly diminishing rebounds.
    // Exact underdamped integration lets successive shots add impulses without restarting the motion.
    private static final float FREQUENCY = 50.0F;
    private static final float DECAY = 15.0F;
    private static final float DAMPED_FREQUENCY = (float) Math.sqrt(FREQUENCY * FREQUENCY - DECAY * DECAY);
    private static final float MAX_ANGLE = 0.012F;
    private float previousAngle;
    private float angle;
    private float velocity;

    void kick(float impulse) {
        velocity = Math.clamp(velocity + impulse, -1.2F, 1.2F);
    }

    void update(float seconds) {
        previousAngle = angle;
        float decay = (float) Math.exp(-DECAY * seconds);
        float cosine = (float) Math.cos(DAMPED_FREQUENCY * seconds);
        float sine = (float) Math.sin(DAMPED_FREQUENCY * seconds) / DAMPED_FREQUENCY;
        float next = decay * (angle * cosine + (velocity + DECAY * angle) * sine);
        velocity = decay * (velocity * cosine - (DECAY * velocity + FREQUENCY * FREQUENCY * angle) * sine);
        angle = Math.clamp(next, -MAX_ANGLE, MAX_ANGLE);
        if (angle != next) velocity = 0.0F;
    }

    float sample(float alpha) {
        return previousAngle + (angle - previousAngle) * Math.clamp(alpha, 0.0F, 1.0F);
    }

    void clear() {
        previousAngle = angle = velocity = 0.0F;
    }

    static float shotImpulse(float oldAmplitude, float aimProgress) {
        return oldAmplitude * 35.0F * (1.0F - 0.60F * Math.clamp(aimProgress, 0.0F, 1.0F));
    }
}
