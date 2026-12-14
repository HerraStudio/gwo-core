package com.sgr792.gwo.client.arm;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.runtime.RuntimeBoneRenderStatus;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.joml.Matrix4f;

/** Resolves rigid child geometry once, keeping its authored transform relative to its arm part. */
final class RigidArmParts {
    private static final Set<String> PARTS = Set.of("L_MALE", "L_SLIM", "L_MALE_LAYER", "L_SLIM_LAYER",
            "R_MALE", "R_SLIM", "R_MALE_LAYER", "R_SLIM_LAYER");
    private final Map<String, Binding> bindings = new HashMap<>();
    private GltfModelCache.BakedGltfModel model;
    private String baseName = "";
    private String layerName = "";

    void configure(GltfModelCache.BakedGltfModel model, String baseName, String layerName) {
        if (this.model == model && this.baseName.equals(baseName) && this.layerName.equals(layerName)) return;
        this.model = model;
        this.baseName = baseName;
        this.layerName = layerName;
        bindings.clear();
        // Skinned models keep their existing joint-based selection and pose path.
        if (model == null || model.jmeRuntime() != null) return;
        for (String node : model.nodeNames()) {
            if (PARTS.contains(node)) continue;
            String owner = owner(model, node);
            if (!baseName.equals(owner) && !layerName.equals(owner)) continue;
            var parent = model.nodeInfo(owner);
            var child = model.nodeInfo(node);
            if (parent == null || child == null || !parent.globalTransform().isFinite()
                    || Math.abs(parent.globalTransform().determinant()) < 1.0E-8F) continue;
            Matrix4f relative = new Matrix4f(parent.globalTransform()).invert().mul(child.globalTransform());
            bindings.put(node, new Binding(node, layerName.equals(owner), relative));
        }
    }

    private static String owner(GltfModelCache.BakedGltfModel model, String node) {
        Set<String> visited = new HashSet<>();
        String cursor = node;
        while (cursor != null && visited.add(cursor)) {
            if (PARTS.contains(cursor)) return cursor;
            var info = model.nodeInfo(cursor);
            cursor = info == null ? null : info.parent();
        }
        return null;
    }

    void update(Matrix4f basePose, Matrix4f layerPose, boolean layerVisible) {
        for (Binding binding : bindings.values()) {
            binding.global.set(binding.layer ? layerPose : basePose).mul(binding.relative);
            binding.status.update(binding.global, binding.global, !binding.layer || layerVisible);
        }
    }

    RuntimeBoneRenderStatus status(String node) {
        Binding binding = bindings.get(node);
        return binding == null ? null : binding.status;
    }

    void clear() {
        model = null;
        baseName = "";
        layerName = "";
        bindings.clear();
    }

    private static final class Binding {
        final boolean layer;
        final Matrix4f relative;
        final Matrix4f global = new Matrix4f();
        final RuntimeBoneRenderStatus status;

        Binding(String name, boolean layer, Matrix4f relative) {
            this.layer = layer;
            this.relative = relative;
            this.status = new RuntimeBoneRenderStatus(name);
        }
    }
}
