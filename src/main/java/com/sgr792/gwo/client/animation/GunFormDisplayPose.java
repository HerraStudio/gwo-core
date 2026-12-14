package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.content.GunDefinition;
import java.util.*;

/** Samples articulated weapon parts without importing first-person camera/hand placement. */
public final class GunFormDisplayPose {
    private static final Map<Key, GunAnimationCache.Clip> CACHE = new LinkedHashMap<>();
    private GunFormDisplayPose() {}
    /** Preview-only authored snapshot; gameplay and passive world poses keep their existing policy. */
    public static AnimationPose preview(GltfModelCache.BakedGltfModel model, GunDefinition definition,
                                        GunAnimationCache.AnimationSet animations) {
        String state = definition.modifyScreenTransform().poseClip();
        if (state == null || state.isBlank()) return create(model, definition, animations);
        var clip = animations.clip(definition.animationClip(state));
        if (clip == null) return create(model, definition, animations);
        return fixedFrame(model, animations, clip);
    }

    public static AnimationPose workbench(GltfModelCache.BakedGltfModel model, GunDefinition definition,
                                         GunAnimationCache.AnimationSet idle) {
        String name = definition.animationClip("idle");
        var clip = idle.clip(name);
        if (clip == null || definition.transformation() != null) return create(model, definition, idle, clip);
        return fixedFrame(model, idle, clip);
    }

    private static AnimationPose fixedFrame(GltfModelCache.BakedGltfModel model,
                                            GunAnimationCache.AnimationSet animations, GunAnimationCache.Clip clip) {
        if (!model.hasNativePose()) return new AnimationPose(model, clip, 0.0F, false);
        String name = animations.clips().entrySet().stream().filter(e -> e.getValue() == clip)
                .map(Map.Entry::getKey).findFirst().orElseThrow();
        var layer = new com.sgr792.gwo.media.RuntimePose.Layer(name, "", 0, 1,
                com.sgr792.gwo.media.RuntimePose.Reference.OVERRIDE, false, false, false, false,
                false, false, "", 0, 0, List.of(), "", List.of(), List.of(), 0);
        return AnimationPose.nativeDisplay(model, animations,
                new com.sgr792.gwo.media.RuntimePose.Graph("", "", 0, List.of(layer)));
    }
    public static AnimationPose create(GltfModelCache.BakedGltfModel model, GunDefinition definition,
                                       GunAnimationCache.AnimationSet animations) {
        var clip = definition.transformation() == null ? null
                : animations.clip(definition.animationClip(definition.poseGraph().baseClip()));
        return create(model, definition, animations, clip);
    }

    private static AnimationPose create(GltfModelCache.BakedGltfModel model, GunDefinition definition,
                                        GunAnimationCache.AnimationSet animations, GunAnimationCache.Clip clip) {
        var form = definition.transformation();
        if (model.hasNativePose()) {
            var layers = new ArrayList<com.sgr792.gwo.media.RuntimePose.Layer>();
            if (form != null) {
                if (clip != null) {
                    String name = animations.clips().entrySet().stream().filter(e -> e.getValue() == clip)
                            .map(Map.Entry::getKey).findFirst().orElseThrow();
                    var mask = java.util.stream.StreamSupport.stream(model.nodeNames().spliterator(), false)
                            .filter(b -> descendantOf(model, b, form.displayRoot()))
                            .map(b -> new com.sgr792.gwo.media.RuntimePose.MaskBone(b, false)).toList();
                    // Empty native masks mean all bones, so omit the layer when the subtree is absent.
                    if (!mask.isEmpty()) layers.add(new com.sgr792.gwo.media.RuntimePose.Layer(name, "", 0, 1,
                            com.sgr792.gwo.media.RuntimePose.Reference.OVERRIDE, false, false, false, false,
                            false, false, "", 0, 0, mask, "", List.of(), List.of(), 0));
                }
            }
            return AnimationPose.nativeDisplay(model, animations,
                    new com.sgr792.gwo.media.RuntimePose.Graph("", "", 0, layers));
        }
        if (form == null) return AnimationPose.bindPose(model);
        if (clip == null) return AnimationPose.bindPose(model);
        var key = new Key(model, clip, form.displayRoot());
        var filtered = CACHE.get(key);
        if (filtered == null) {
            Map<String, GunAnimationCache.BoneAnimation> bones = new HashMap<>();
            for (var entry : clip.bones().entrySet()) {
                if (descendantOf(model, entry.getKey(), form.displayRoot())) bones.put(entry.getKey(), entry.getValue());
            }
            filtered = new GunAnimationCache.Clip(clip.length(), false, Map.copyOf(bones));
            if (CACHE.size() >= 64) CACHE.clear();
            CACHE.put(key, filtered);
        }
        return new AnimationPose(model, filtered, 0.0F);
    }
    private static boolean descendantOf(GltfModelCache.BakedGltfModel model, String name, String root) {
        if (name.equals(root)) return false;
        var node = model.nodeInfo(name);
        for (int depth=0; node!=null && depth<256; depth++) {
            if (root.equals(node.parent())) return true;
            node = node.parent()==null ? null : model.nodeInfo(node.parent());
        }
        return false;
    }
    private record Key(GltfModelCache.BakedGltfModel model, GunAnimationCache.Clip clip, String root) {}
}
