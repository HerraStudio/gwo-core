package com.sgr792.gwo.client.runtime;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Immutable pose identity containing structure only, never numeric animation values. */
public record PoseStructuralKey(String baseClip, List<Layer> layers, IdentityRef definitionIdentity,
        IdentityRef animationSetIdentity, Object resourceIdentity, String moduleSignature,
        String armProfile, String shaderCompatibility) {
    public PoseStructuralKey { layers = layers == null ? List.of() : List.copyOf(layers); }

    public static PoseStructuralKey from(RuntimePoseGraph.Graph graph, Object definitionIdentity,
            Object animationSetIdentity, Object resourceIdentity, String moduleSignature,
            String armProfile, String shaderCompatibility) {
        RuntimePoseGraph.Graph safe = graph == null
                ? new RuntimePoseGraph.Graph(new RuntimePoseGraph.BaseNode("", 0, false), List.of()) : graph;
        List<Layer> layers = safe.layers().stream().map(Layer::from).toList();
        return new PoseStructuralKey(safe.base().clipName(), layers, IdentityRef.of(definitionIdentity),
                IdentityRef.of(animationSetIdentity), resourceIdentity, safe(moduleSignature),
                safe(armProfile), safe(shaderCompatibility));
    }

    /** Allocation-free structural probe used before building a replacement immutable key. */
    public boolean matchesStructure(RuntimePoseGraph.Graph graph, Object definition, Object animationSet,
                                    String modules, String arm, String shader) {
        if (graph == null || graph.base() == null) return false;
        if (!Objects.equals(baseClip, graph.base().clipName())
                || !definitionIdentity.refersTo(definition) || !animationSetIdentity.refersTo(animationSet)
                || !moduleSignature.equals(safe(modules)) || !armProfile.equals(safe(arm))
                || !shaderCompatibility.equals(safe(shader)) || layers.size() != graph.layers().size()) return false;
        for (int i = 0; i < layers.size(); i++) {
            if (!layers.get(i).matches(graph.layers().get(i))) return false;
        }
        return true;
    }
    private static String safe(String value) { return value == null ? "" : value; }

    /** Equality is deliberately reference identity and cannot drift with a mutable value's equals implementation. */
    public static final class IdentityRef {
        private final Object value;
        private final int hash;
        private IdentityRef(Object value) { this.value = value; this.hash = System.identityHashCode(value); }
        public static IdentityRef of(Object value) { return new IdentityRef(value); }
        boolean refersTo(Object other) { return value == other; }
        @Override public boolean equals(Object other) {
            return other instanceof IdentityRef ref && value == ref.value;
        }
        @Override public int hashCode() { return hash; }
        @Override public String toString() { return value == null ? "null" : value.getClass().getName() + "@" + Integer.toHexString(hash); }
    }

    public record Layer(String graphLayer, String stateName, String clipName, String blend,
                        List<String> boneMask, List<String> excludeMask, List<String> channelMask,
                        List<String> configuredChannels, int priority, boolean enabled,
                        java.util.Map<String, String> conditions, List<Integer> actionProgressWeight,
                        String weightCurve,
                        boolean loop, boolean suppressAim, boolean suppressEmpty,
                        java.util.Map<String, String> stateConditions, String pairedState, String pairedClip,
                        String magazinePoseRoot, float magazinePoseTime, String recoilArmMode, String followSource, List<String> followTargets) {
        static Layer from(RuntimePoseGraph.LayerNode node) {
            var graph = node.graphSettings(); var channel = node.channel();
            return new Layer(safe(node.graphLayer()), safe(node.stateName()), safe(node.clipName()),
                    safe(node.blend()), graph == null ? List.of() : List.copyOf(graph.boneMask()),
                    graph == null ? List.of() : List.copyOf(graph.excludeBoneMask()),
                    channel == null ? List.of() : List.copyOf(channel.boneMask()),
                    graph == null ? List.of() : List.copyOf(graph.channels()), graph == null ? 0 : graph.priority(),
                    graph == null || graph.enabled(), graph == null ? java.util.Map.of() : java.util.Map.copyOf(graph.conditions()),
                    graph == null || graph.actionProgressWeight() == null ? List.of()
                            : java.util.Arrays.stream(graph.actionProgressWeight()).boxed().toList(),
                    graph == null ? "" : safe(graph.weightCurve()),
                    channel != null && channel.loop(), channel != null && channel.suppressAimAdditive(),
                    channel != null && channel.suppressEmptyAdditive(),
                    channel == null ? java.util.Map.of() : java.util.Map.copyOf(channel.stateConditions()),
                    safe(node.pairedStateName()), safe(node.pairedClipName()),
                    safe(node.magazinePoseRoot()), node.magazinePoseTime(), channel == null ? "auto" : channel.recoilArmMode(),
                    channel == null ? "" : safe(channel.followSourceBone()), channel == null ? List.of() : channel.followTargetBones());
        }

        private static boolean sameConditions(Map<String, String> cached, Map<String, String> current) {
            // Copying a custom map applies the same String key equality as Layer.from.
            return cached == current || current != null && cached.equals(Map.copyOf(current));
        }

        boolean matches(RuntimePoseGraph.LayerNode node) {
            var graph = node.graphSettings(); var channel = node.channel();
            if (!graphLayer.equals(safe(node.graphLayer())) || !stateName.equals(safe(node.stateName()))
                    || !clipName.equals(safe(node.clipName())) || !blend.equals(safe(node.blend()))
                    || !pairedState.equals(safe(node.pairedStateName())) || !pairedClip.equals(safe(node.pairedClipName()))
                    || !magazinePoseRoot.equals(safe(node.magazinePoseRoot()))
                    || Float.compare(magazinePoseTime, node.magazinePoseTime()) != 0) return false;
            if (!recoilArmMode.equals(channel == null ? "auto" : channel.recoilArmMode())
                    || !followSource.equals(channel == null ? "" : safe(channel.followSourceBone()))
                    || !Objects.equals(followTargets, channel == null ? List.of() : channel.followTargetBones())) return false;
            if (!boneMask.equals(graph == null ? List.of() : graph.boneMask())
                    || !excludeMask.equals(graph == null ? List.of() : graph.excludeBoneMask())
                    || !channelMask.equals(channel == null ? List.of() : channel.boneMask())
                    || !configuredChannels.equals(graph == null ? List.of() : graph.channels())
                    || priority != (graph == null ? 0 : graph.priority())
                    || enabled != (graph == null || graph.enabled())
                    || !sameConditions(conditions, graph == null ? Map.of() : graph.conditions())
                    || !weightCurve.equals(graph == null ? "" : safe(graph.weightCurve()))
                    || loop != (channel != null && channel.loop())
                    || suppressAim != (channel != null && channel.suppressAimAdditive())
                    || suppressEmpty != (channel != null && channel.suppressEmptyAdditive())
                    || !sameConditions(stateConditions, channel == null ? Map.of() : channel.stateConditions())) return false;
            int[] ramp = graph == null ? null : graph.actionProgressWeight();
            if (ramp == null) return actionProgressWeight.isEmpty();
            if (actionProgressWeight.size() != ramp.length) return false;
            for (int i = 0; i < ramp.length; i++) if (actionProgressWeight.get(i) != ramp[i]) return false;
            return true;
        }
    }
}
