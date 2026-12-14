package com.sgr792.gwo.client.camera;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.client.render.context.FirstPersonGunRenderContext;
import com.sgr792.gwo.client.render.context.RenderGraphMarkerResolver;
import com.sgr792.gwo.content.GunDefinition;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class GunCameraRig {
    private GunCameraRig() {
    }

    public static boolean enabled(GunDefinition definition, ItemDisplayContext context) {
        if (context != ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                && context != ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            return false;
        }
        GunDefinition.DisplayTransform transform = definition.firstPersonTransform();
        return transform != null && transform.useCameraTransform();
    }

    public static String cameraNode(JmeBonePoseSampler sampler, GunDefinition.DisplayTransform transform) {
        if (sampler.nativeBacked()) return NativeCameraRig.cameraNode(NativeCameraRig.read(sampler), transform);
        if (transform != null && transform.cameraNode() != null) {
            String configured = resolveNodeAlias(sampler, transform.cameraNode());
            if (configured != null) {
                return configured;
            }
        }
        if (transform != null && transform.anchorNode() != null) {
            String configured = resolveNodeAlias(sampler, transform.anchorNode());
            if (configured != null) {
                return configured;
            }
        }
        return sampler.hasBone("tag_view") ? "tag_view" : null;
    }

    public static String visualAnchorNode(JmeBonePoseSampler sampler, GunDefinition.DisplayTransform transform) {
        if (sampler.nativeBacked()) return NativeCameraRig.visualNode(NativeCameraRig.read(sampler), transform);
        if (transform != null && transform.anchorNode() != null) {
            String configured = resolveNodeAlias(sampler, transform.anchorNode());
            if (configured != null) {
                return configured;
            }
        }
        if (sampler.hasBone("tag_camera")) {
            return "tag_camera";
        }
        return cameraNode(sampler, transform);
    }

    private static String resolveNodeAlias(JmeBonePoseSampler sampler, String nodeName) {
        if (nodeName == null || nodeName.isBlank()) return null;
        if (sampler.hasBone(nodeName)) return nodeName;
        return null;
    }

    public static void applyCameraAnchor(PoseStack poseStack, JmeBonePoseSampler sampler,
                                         GunDefinition.DisplayTransform transform) {
        applyCameraAnchor(poseStack, null, sampler, transform);
    }

    public static void applyCameraAnchor(PoseStack poseStack, FirstPersonGunRenderContext context,
                                         JmeBonePoseSampler sampler, GunDefinition.DisplayTransform transform) {
        if (sampler.nativeBacked()) {
            var anchors = NativeCameraRig.read(sampler);
            String name = NativeCameraRig.visualNode(anchors, transform);
            if (name != null) poseStack.mulPose(NativeCameraRig.marker(NativeCameraRig.endpoint(anchors, name), false).invert());
            return;
        }
        String nodeName = visualAnchorNode(sampler, transform);
        if (nodeName == null) return;
        var marker = RenderGraphMarkerResolver.resolve(
                context, sampler, nodeName, null, true);
        if (marker != null) {
            poseStack.mulPose(new Matrix4f(marker.matrix()).invert());
        }
    }

    public static CameraSample sample(JmeBonePoseSampler sampler,
                                      GunDefinition.DisplayTransform transform, float positionScale) {
        return sample(null, sampler, transform, positionScale);
    }

    public static CameraSample sample(FirstPersonGunRenderContext context, JmeBonePoseSampler sampler,
                                      GunDefinition.DisplayTransform transform, float positionScale) {
        if (sampler.nativeBacked()) return NativeCameraRig.sample(NativeCameraRig.read(sampler), transform, positionScale);
        String nodeName = cameraNode(sampler, transform);
        if (nodeName == null) {
            return CameraSample.ZERO;
        }
        var currentMarker = RenderGraphMarkerResolver.resolve(
                context, sampler, nodeName, null, true);
        if (currentMarker == null) return CameraSample.ZERO;
        Matrix4f current = currentMarker.matrix();
        String rotationNodeName = cameraAnimationNode(sampler, transform, nodeName);
        var rotationMarker = nodeName.equals(rotationNodeName) ? currentMarker : RenderGraphMarkerResolver.resolve(
                context, sampler, rotationNodeName, null, true);
        Matrix4f rotationCurrent = rotationMarker == null ? current : rotationMarker.matrix();
        Matrix4f bind = sampler.markerBindGlobal(rotationNodeName);
        Matrix4f delta = new Matrix4f(rotationCurrent).mul(new Matrix4f(bind).invert());
        Quaternionf rotation = delta.getUnnormalizedRotation(new Quaternionf()).normalize();
        Vector3f euler = eulerXYZ(rotation);
        Vector3f currentPosition = current.getTranslation(new Vector3f());
        Vector3f offset = blenderGunCameraOffset(currentPosition).mul(positionScale);
        return new CameraSample(nodeName, euler.x, euler.y, euler.z, offset);
    }

    private static String cameraAnimationNode(JmeBonePoseSampler sampler,
                                              GunDefinition.DisplayTransform transform,
                                              String fallbackNode) {
        String visual = visualAnchorNode(sampler, transform);
        if (visual != null) {
            return visual;
        }
        if (sampler.hasBone("tag_camera")) {
            return "tag_camera";
        }
        return fallbackNode;
    }

    private static Vector3f blenderGunCameraOffset(Vector3f position) {
        // Blender gun convention: +X forward, +Y left, +Z up.
        // CameraMixin consumes local offset as X=left, Y=up, Z=forward.
        return new Vector3f(position.y, position.z, position.x);
    }

    public static Vector3f eulerXYZ(Quaternionf q) {
        float sinX = 2.0F * (q.w * q.x + q.y * q.z);
        float cosX = 1.0F - 2.0F * (q.x * q.x + q.y * q.y);
        float x = (float) Math.atan2(sinX, cosX);
        float sinY = 2.0F * (q.w * q.y - q.z * q.x);
        float y = Math.abs(sinY) >= 1.0F
                ? (float) Math.copySign(Math.PI / 2.0, sinY)
                : (float) Math.asin(sinY);
        float sinZ = 2.0F * (q.w * q.z + q.x * q.y);
        float cosZ = 1.0F - 2.0F * (q.y * q.y + q.z * q.z);
        float z = (float) Math.atan2(sinZ, cosZ);
        return new Vector3f(x, y, z);
    }

    public record CameraSample(String nodeName, float pitch, float yaw, float roll, Vector3f localOffset) {
        public static final CameraSample ZERO = new CameraSample("", 0.0F, 0.0F, 0.0F, new Vector3f());
    }
}
