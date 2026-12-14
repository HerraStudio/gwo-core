package com.sgr792.gwo.client.render.preview;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Frame-rate independent camera transition, interruptible without resetting the visible pose. */
public final class RefitCameraTransition {
    private final Vector3f fromPosition = new Vector3f(), toPosition = new Vector3f();
    private final Quaternionf fromRotation = new Quaternionf(), toRotation = new Quaternionf();
    private float fromZoom = 1, toZoom = 1;
    private long start, duration;

    public void target(Vector3f position, Quaternionf rotation, float zoom, long now, int milliseconds) {
        float t = progress(now);
        fromPosition.lerp(toPosition, t);
        fromRotation.slerp(toRotation, t).normalize();
        fromZoom += (toZoom - fromZoom) * t;
        toPosition.set(position);
        toRotation.set(rotation).normalize();
        toZoom = zoom;
        start = now;
        duration = milliseconds * 1_000_000L;
    }

    public Matrix4f sample(long now) {
        float t = progress(now);
        return new Matrix4f().translation(new Vector3f(fromPosition).lerp(toPosition, t))
                .rotate(new Quaternionf(fromRotation).slerp(toRotation, t))
                .scale(fromZoom + (toZoom - fromZoom) * t);
    }

    private float progress(long now) {
        float t = duration <= 0 ? 1 : Math.clamp((float) ((double) (now - start) / duration), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
