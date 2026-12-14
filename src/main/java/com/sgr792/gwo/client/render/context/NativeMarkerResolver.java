package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.media.RuntimePose;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.joml.Matrix4f;

/** Resolves only public semantic endpoints. General bone sampling remains unavailable. */
public final class NativeMarkerResolver {
    private static final Map<String, RuntimePose.Marker> ROLES = Stream.of(RuntimePose.Marker.values())
            .filter(role -> role != RuntimePose.Marker.DISPLAY_ROOT)
            .collect(Collectors.toUnmodifiableMap(RuntimePose.Marker::boneName, role -> role));
    private NativeMarkerResolver() {}

    /** Fixed display-origin capability, deliberately separate from named bone lookup. */
    public static Matrix4f displayRoot(RuntimePose pose) {
        try {
            var anchor = pose.marker(RuntimePose.Marker.DISPLAY_ROOT);
            return anchor == null ? null : JmeBonePoseSampler.correctMarkerMatrix(new Matrix4f().set(anchor.global()));
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
    }

    public static boolean supports(String name) {
        return ROLES.containsKey(name == null ? "" : name)
                || "tag_view".equals(name) || "tag_camera".equals(name) || cartridgeName(name);
    }
    public static boolean cartridgeName(String name) {
        if(name==null||name.length()<=7||name.length()>13||!name.startsWith("j_ammo_"))return false;
        int number=0;for(int i=7;i<name.length();i++){char c=name.charAt(i);if(c<'0'||c>'9')return false;number=number*10+c-'0';}
        return number<4096;
    }

    /** Capture only admitted bind endpoints, then release the temporary CPU-only native pose. */
    static Map<String, Matrix4f> bindMarkers(com.sgr792.gwo.client.GltfModelCache.BakedGltfModel model) {
        Map<String, Matrix4f> result = new java.util.LinkedHashMap<>();
        try (RuntimePose pose = model.openNativeRestPose()) {
            for (var role : RuntimePose.Marker.values()) {
                if (role == RuntimePose.Marker.DISPLAY_ROOT) continue;
                var anchor = pose.marker(role);
                if (anchor != null) result.put(role.boneName(), new Matrix4f().set(anchor.bind()));
            }
            var camera = pose.cameraAnchors();
            for(String name:model.nodeNames())if(cartridgeName(name)) {
                var anchor=pose.cartridge(name);if(anchor!=null)result.put(name,new Matrix4f().set(anchor.bind()));
            }
            if (camera.view() != null) result.put("tag_view", new Matrix4f().set(camera.view().bind()));
            if (camera.camera() != null) result.put("tag_camera", new Matrix4f().set(camera.camera().bind()));
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
        return result;
    }

    public static Matrix4f resolve(RuntimePose pose, String name, boolean markerSpace, boolean bind) {
        if (name == null || name.isBlank()) return null;
        try {
            float[] values;
            if (name.equals("tag_view") || name.equals("tag_camera")) {
                var anchors = pose.cameraAnchors();
                var anchor = name.equals("tag_view") ? anchors.view() : anchors.camera();
                if (anchor == null) return null;
                values = bind ? anchor.bind() : anchor.global();
            } else if(cartridgeName(name)) {
                var anchor=pose.cartridge(name);if(anchor==null)return null;
                values=bind?anchor.bind():anchor.global();
            } else {
                var role = ROLES.get(name);
                if (role == null) throw new IllegalStateException("Protected marker requires a signed capability: " + name);
                var anchor = pose.marker(role);
                if (anchor == null) return null;
                values = bind ? anchor.bind() : anchor.global();
            }
            Matrix4f matrix = new Matrix4f().set(values);
            return markerSpace ? JmeBonePoseSampler.correctMarkerMatrix(matrix) : matrix;
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
    }
}
