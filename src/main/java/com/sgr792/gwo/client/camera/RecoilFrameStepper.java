package com.sgr792.gwo.client.camera;

/**
 * Advances recoil at a fixed rate from render-frame time without relying on a queued background
 * task. The clock is deliberately reset while inactive so a world load cannot replay menu time.
 */
final class RecoilFrameStepper {
    private final long stepNanos;
    private final int maxCatchUpSteps;
    private long lastFrameNanos = Long.MIN_VALUE;
    private long accumulatedNanos;

    RecoilFrameStepper(long stepNanos, int maxCatchUpSteps) {
        if (stepNanos <= 0L) throw new IllegalArgumentException("stepNanos must be positive");
        if (maxCatchUpSteps <= 0) throw new IllegalArgumentException("maxCatchUpSteps must be positive");
        this.stepNanos = stepNanos;
        this.maxCatchUpSteps = maxCatchUpSteps;
    }

    int advance(long nowNanos, boolean active, Runnable fixedStep) {
        if (!active) {
            reset();
            return 0;
        }
        if (lastFrameNanos == Long.MIN_VALUE) {
            lastFrameNanos = nowNanos;
            return 0;
        }

        long elapsed = nowNanos - lastFrameNanos;
        lastFrameNanos = nowNanos;
        if (elapsed < 0L) {
            accumulatedNanos = 0L;
            return 0;
        }

        long maxCatchUpNanos = stepNanos * maxCatchUpSteps;
        accumulatedNanos = Math.min(maxCatchUpNanos,
                accumulatedNanos + Math.min(elapsed, maxCatchUpNanos));
        int steps = (int) Math.min(maxCatchUpSteps, accumulatedNanos / stepNanos);
        for (int i = 0; i < steps; i++) {
            fixedStep.run();
        }
        accumulatedNanos -= (long) steps * stepNanos;
        return steps;
    }

    void reset() {
        lastFrameNanos = Long.MIN_VALUE;
        accumulatedNanos = 0L;
    }
}
