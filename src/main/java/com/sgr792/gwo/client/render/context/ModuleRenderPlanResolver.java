package com.sgr792.gwo.client.render.context;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.joml.Matrix4f;

/** Resolves the immutable module render plan and frame-local attachment marker matrices. */
public final class ModuleRenderPlanResolver {
    private ModuleRenderPlanResolver() {
    }

    public static ModuleRenderPlan current(GunRenderContext context) {
        ModuleRenderPlan plan = context.moduleRenderPlan();
        if (plan != null && plan.matches(context.definition(), context.texture())) return plan;
        return ModuleRenderPlanCache.get(context.definition(), context.modules(), context.texture());
    }

    public static Function<String, Matrix4f> rootMarkers(
            GunRenderStatusCache statusCache,
            AnimatedMarkerResolver animatedMarkerResolver) {
        Map<String, Matrix4f> resolved = new HashMap<>();
        var receiverResolver = new ModuleRenderPlan.FrameResolver(anchorNode -> {
            if (anchorNode == null || anchorNode.isBlank() || statusCache == null) return null;
            // Both native and Java status providers return a new marker matrix.
            return statusCache.marker(anchorNode);
        });
        return new ModuleRenderPlan.FrameResolver(anchorNode -> {
            if (anchorNode == null || anchorNode.isBlank()) return null;
            Matrix4f cached = resolved.get(anchorNode);
            if (cached != null) return new Matrix4f(cached);
            if (resolved.containsKey(anchorNode)) return null;
            Matrix4f anchor = receiverResolver.apply(anchorNode);
            if (anchor == null && animatedMarkerResolver != null) {
                Matrix4f animated = animatedMarkerResolver.resolve(receiverResolver, anchorNode);
                if (animated != null) anchor = new Matrix4f(animated);
            }
            resolved.put(anchorNode, anchor);
            return anchor == null ? null : new Matrix4f(anchor);
        });
    }

    public static final class Frame {
        private Function<String, Matrix4f> world;
        private Function<String, Matrix4f> preview;
        private ModuleBonePose[] poses;
        private ModuleBonePose[] previewPoses;

        public ModuleBonePose pose(boolean modify, int index) {
            var values = modify ? previewPoses : poses;
            return values == null ? null : values[index];
        }

        public ModuleBonePose storePose(boolean modify, int size, int index, ModuleBonePose pose) {
            poses(modify, size)[index] = pose;
            return pose;
        }

        private ModuleBonePose[] poses(boolean modify, int size) {
            if (modify) {
                if (previewPoses == null) previewPoses = new ModuleBonePose[size];
                return previewPoses;
            }
            if (poses == null) poses = new ModuleBonePose[size];
            return poses;
        }

        public Function<String, Matrix4f> resolve(boolean modify, GunRenderStatusCache status,
                                                  AnimatedMarkerResolver animated) {
            if (modify) {
                if (preview == null) preview = rootMarkers(status, animated);
                return preview;
            }
            if (world == null) world = rootMarkers(status, animated);
            return world;
        }
    }

    @FunctionalInterface
    public interface AnimatedMarkerResolver {
        Matrix4f resolve(Function<String, Matrix4f> receiverResolver, String anchorNode);
    }
}
