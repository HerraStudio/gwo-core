package com.sgr792.gwo.client.camera;

import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.media.RuntimePose;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Consumer of the two fixed, authenticated camera endpoints; never samples the skeleton. */
final class NativeCameraRig {
    private NativeCameraRig() {}

    static RuntimePose.CameraAnchors read(JmeBonePoseSampler sampler) {
        try { return sampler.nativePose().cameraAnchors(); }
        catch (IOException failure) { throw new UncheckedIOException(failure); }
    }

    static RuntimePose.CameraAnchor endpoint(RuntimePose.CameraAnchors anchors, String name) {
        if (name == null || name.isBlank()) return null;
        return switch (name) {
            case "tag_view" -> anchors.view();
            case "tag_camera" -> anchors.camera();
            default -> throw new IllegalStateException("Protected custom camera anchor needs a signed capability: " + name);
        };
    }

    static String cameraNode(RuntimePose.CameraAnchors anchors, GunDefinition.DisplayTransform transform) {
        if (transform != null && endpoint(anchors, transform.cameraNode()) != null) return transform.cameraNode();
        if (transform != null && endpoint(anchors, transform.anchorNode()) != null) return transform.anchorNode();
        return anchors.view() == null ? null : "tag_view";
    }

    static String visualNode(RuntimePose.CameraAnchors anchors, GunDefinition.DisplayTransform transform) {
        if (transform != null && endpoint(anchors, transform.anchorNode()) != null) return transform.anchorNode();
        return anchors.camera() != null ? "tag_camera" : cameraNode(anchors, transform);
    }

    static Matrix4f marker(RuntimePose.CameraAnchor anchor, boolean bind) {
        return JmeBonePoseSampler.correctMarkerMatrix(new Matrix4f().set(bind ? anchor.bind() : anchor.global()));
    }

    static GunCameraRig.CameraSample sample(RuntimePose.CameraAnchors anchors,
            GunDefinition.DisplayTransform transform, float positionScale) {
        String positionName = cameraNode(anchors, transform);
        if (positionName == null) return GunCameraRig.CameraSample.ZERO;
        String rotationName = visualNode(anchors, transform);
        if (rotationName == null) rotationName = positionName;
        RuntimePose.CameraAnchor rotationAnchor = endpoint(anchors, rotationName);
        Matrix4f delta = marker(rotationAnchor, false).mul(marker(rotationAnchor, true).invert());
        Vector3f euler = GunCameraRig.eulerXYZ(delta.getUnnormalizedRotation(new Quaternionf()).normalize());
        Vector3f position = marker(endpoint(anchors, positionName), false).getTranslation(new Vector3f());
        return new GunCameraRig.CameraSample(positionName, euler.x, euler.y, euler.z,
                new Vector3f(position.y, position.z, position.x).mul(positionScale));
    }
}
