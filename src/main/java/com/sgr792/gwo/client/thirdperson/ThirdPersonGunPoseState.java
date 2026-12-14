package com.sgr792.gwo.client.thirdperson;

public final class ThirdPersonGunPoseState {
    private float lastProgress;
    private float progress;
    private int shootHoldTicks;
    private boolean aiming;
    private boolean shooting;
    private boolean sprinting;

    public enum PoseTarget {
        RAISED,
        LOWERED_BY_SPRINT,
        LOWERED
    }

    public void markShot(int holdTicks) {
        shootHoldTicks = Math.max(shootHoldTicks, Math.max(0, holdTicks));
    }

    public void tick(boolean aiming, boolean shooting, boolean sprinting,
                     float raiseSpeed, float lowerSpeed, int shootHoldTicks, float sprintLowerWeight) {
        lastProgress = progress;
        if (shooting) {
            markShot(shootHoldTicks);
        }
        boolean heldByShot = this.shootHoldTicks > 0;
        this.aiming = aiming;
        this.shooting = shooting || heldByShot;
        this.sprinting = sprinting;
        PoseTarget target = poseTarget(aiming, shooting, heldByShot, sprinting, sprintLowerWeight);
        switch (target) {
            case RAISED -> progress = moveToward(progress, 1.0F, raiseSpeed);
            case LOWERED_BY_SPRINT -> progress = moveToward(progress, 0.0F,
                    lowerSpeed * Math.max(1.0F, sprintLowerWeight));
            case LOWERED -> progress = moveToward(progress, 0.0F, lowerSpeed);
        }
        if (!shooting && this.shootHoldTicks > 0) {
            this.shootHoldTicks--;
        }
    }

    static PoseTarget poseTarget(boolean aiming, boolean shooting, boolean heldByShot,
                                 boolean sprinting, float sprintLowerWeight) {
        if (aiming || shooting || heldByShot) {
            return PoseTarget.RAISED;
        }
        if (sprinting && sprintLowerWeight > 0.0F) {
            return PoseTarget.LOWERED_BY_SPRINT;
        }
        return PoseTarget.LOWERED;
    }

    public float progress(float partialTick) {
        float t = Math.clamp(partialTick, 0.0F, 1.0F);
        return lastProgress + (progress - lastProgress) * t;
    }

    public boolean aiming() { return aiming; }
    public boolean shooting() { return shooting; }
    public boolean sprinting() { return sprinting; }

    public void clear() {
        lastProgress = 0.0F;
        progress = 0.0F;
        shootHoldTicks = 0;
        aiming = false;
        shooting = false;
        sprinting = false;
    }

    private static float moveToward(float value, float target, float step) {
        float amount = Math.max(0.0F, step);
        if (value < target) return Math.min(target, value + amount);
        if (value > target) return Math.max(target, value - amount);
        return value;
    }
}
