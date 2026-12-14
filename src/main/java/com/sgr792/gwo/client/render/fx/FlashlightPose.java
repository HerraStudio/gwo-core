package com.sgr792.gwo.client.render.fx;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Matches the gun renderer's model-view transform for world-held emitters. */
final class FlashlightPose {
    private FlashlightPose() {}
    static Matrix4f viewEmitter(boolean firstPerson, Matrix4fc modelView, Matrix4fc gun,
                                Matrix4fc attachment, Matrix4fc emitter) {
        // First-person gun poses are already camera-space; world items still need ModelView.
        Matrix4f result = firstPerson ? new Matrix4f() : new Matrix4f(modelView);
        return result.mul(gun).mul(attachment).mul(emitter);
    }
}
