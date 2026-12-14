package com.sgr792.gwo.client.camera;

import net.neoforged.neoforge.client.event.ViewportEvent;

public final class GunCameraAnimationHandler {
    public static final GunCameraAnimationHandler INSTANCE = new GunCameraAnimationHandler();

    private float pitch;
    private float yaw;
    private float roll;

    private GunCameraAnimationHandler() {
    }

    public void setRadians(float pitch, float yaw, float roll) {
        this.pitch = pitch;
        this.yaw = yaw;
        this.roll = roll;
    }

    public void apply(ViewportEvent.ComputeCameraAngles event) {
        if (pitch == 0.0F && yaw == 0.0F && roll == 0.0F) {
            return;
        }
        event.setPitch(event.getPitch() + (float) Math.toDegrees(pitch));
        event.setYaw(event.getYaw() + (float) Math.toDegrees(yaw));
        event.setRoll(event.getRoll() + (float) Math.toDegrees(roll));
    }

    public void clear() {
        pitch = 0.0F;
        yaw = 0.0F;
        roll = 0.0F;
    }
}
