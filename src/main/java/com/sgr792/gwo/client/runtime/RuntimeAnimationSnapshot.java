package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.client.render.context.PoseUpdate;

import com.sgr792.gwo.client.animation.GunAnimationCache;
import com.sgr792.gwo.content.GunDefinition;
import net.minecraft.world.item.ItemStack;

public record RuntimeAnimationSnapshot(RuntimePoseGraph.Graph poseGraph, ActionLayer actionLayer) {
    public static RuntimeAnimationSnapshot capture() {
        return capture(null, null);
    }

    public static RuntimeAnimationSnapshot capture(GunDefinition definition,
                                                   GunAnimationCache.AnimationSet animationSet) {
        return capture(definition, animationSet, null);
    }

    public static RuntimeAnimationSnapshot capture(GunDefinition definition,
                                                   GunAnimationCache.AnimationSet animationSet,
                                                   RuntimeBaseSample baseSample) {
        return capture(definition, animationSet, baseSample, ItemStack.EMPTY);
    }

    public static RuntimeAnimationSnapshot capture(GunDefinition definition,
                                                   GunAnimationCache.AnimationSet animationSet,
                                                   RuntimeBaseSample baseSample,
                                                   ItemStack stack) {
        RuntimePoseGraph.Graph graph;

            graph = RuntimePoseGraph.resolve(definition, animationSet, baseSample, stack);

        RuntimePoseGraph.LayerNode primary = graph.primaryAction();
        ActionLayer action = primary == null
                ? null
                : new ActionLayer(primary.stateName(), primary.clipName(), primary.timeSeconds(),
                primary.weight(), primary.channel());
        return new RuntimeAnimationSnapshot(graph, action);
    }

    public static RuntimeAnimationSnapshot captureWithAim(GunDefinition definition,
            GunAnimationCache.AnimationSet animationSet, RuntimeBaseSample baseSample, ItemStack stack,
            RuntimePoseGraph.AimProgressProvider aim) {
        RuntimePoseGraph.Graph graph;

            graph = RuntimePoseGraph.resolve(definition, animationSet, baseSample, stack, aim);

        RuntimePoseGraph.LayerNode primary=graph.primaryAction();
        ActionLayer action=primary==null?null:new ActionLayer(primary.stateName(),primary.clipName(),
                primary.timeSeconds(),primary.weight(),primary.channel());
        return new RuntimeAnimationSnapshot(graph,action);
    }
    public static RuntimeAnimationSnapshot captureWithAimView(GunDefinition definition,
            GunAnimationCache.AnimationSet animations,RuntimeBaseSample base,PoseConditionStateView view,
            RuntimePoseGraph.AimProgressProvider aim){
        RuntimePoseGraph.Graph graph=RuntimePoseGraph.resolveView(definition,animations,base,view,aim);
        RuntimePoseGraph.LayerNode primary=graph.primaryAction();
        ActionLayer action=primary==null?null:new ActionLayer(primary.stateName(),primary.clipName(),primary.timeSeconds(),primary.weight(),primary.channel());
        return new RuntimeAnimationSnapshot(graph,action);
    }

    public static RuntimeAnimationSnapshot empty() {
        return new RuntimeAnimationSnapshot(new RuntimePoseGraph.Graph(
                new RuntimePoseGraph.BaseNode("idle", 0.0F, false), java.util.List.of()), null);
    }

    public boolean hasAction() {
        return actionLayer != null && actionLayer.clipName() != null && !actionLayer.clipName().isBlank();
    }

    public String signature() {
        return poseGraph == null ? "" : poseGraph.signature();
    }

    public String cacheSignature() {
        return poseGraph == null ? "" : poseGraph.cacheSignature();
    }

    public PoseStructuralKey structuralKey(String definitionIdentity, String animationSetIdentity,
            String resourceIdentity, String moduleSignature, String armProfile, String shaderCompatibility) {
        return poseGraph.structuralKey(definitionIdentity, animationSetIdentity, resourceIdentity,
                moduleSignature, armProfile, shaderCompatibility);
    }

    public PoseUpdate update(RuntimeBaseSample base, float aim, float recoil, float actionProgress,
                             java.util.Map<String, String> variables) {
        return PoseUpdate.from(this, base, aim, recoil, actionProgress, variables);
    }

    public java.util.List<String> debugLines() {
        if (poseGraph == null) return java.util.List.of("pose: none");
        java.util.List<String> lines = new java.util.ArrayList<>();
        lines.add("pose.base: " + poseGraph.base().clipName());
        lines.add("pose.layers: " + poseGraph.layers().size());
        for (RuntimePoseGraph.LayerNode layer : poseGraph.layers()) {
            String mask = "";
            if (layer.graphSettings() != null) {
                if (!layer.graphSettings().boneMask().isEmpty()) {
                    mask += " mask=" + layer.graphSettings().boneMask();
                }
                if (!layer.graphSettings().excludeBoneMask().isEmpty()) {
                    mask += " exclude=" + layer.graphSettings().excludeBoneMask();
                }
                if (!layer.graphSettings().conditions().isEmpty()) {
                    mask += " when=" + layer.graphSettings().conditions();
                }
                mask += " actionRamp=" + java.util.Arrays.toString(layer.graphSettings().actionProgressWeight());
            }
            String paired = "";
            if (layer.pairedClipName() != null && !layer.pairedClipName().isBlank()
                    && layer.pairedWeight() > 0.0F) {
                paired = String.format(java.util.Locale.ROOT, " paired=%s pair=%.0f%% pair_t=%.3f",
                        layer.pairedClipName(), layer.pairedWeight() * 100.0F, layer.pairedTimeSeconds());
            }
            lines.add(String.format(java.util.Locale.ROOT, "pose.%s: %s t=%.3f %.0f%% %s%s%s",
                    layer.graphLayer(), layer.clipName(), layer.timeSeconds(),
                    layer.weight() * 100.0F, layer.blend(), paired, mask));
        }
        return java.util.List.copyOf(lines);
    }

    public record ActionLayer(String stateName, String clipName, float timeSeconds, float weight,
                              GunDefinition.AnimationChannel channel) {}
}
