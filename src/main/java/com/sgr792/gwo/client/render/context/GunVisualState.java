package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.render.TransparentNodeMatcher;
import com.sgr792.gwo.client.render.gpu.GltfRenderMaterial;
import com.sgr792.gwo.content.GunDefinition;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class GunVisualState {
    public static final GunVisualState EMPTY = new GunVisualState(List.of());

    private final List<TransparentEntry> transparentEntries;

    private GunVisualState(List<TransparentEntry> transparentEntries) {
        this.transparentEntries = transparentEntries;
    }

    public static GunVisualState of(GunDefinition definition, GltfRenderMaterial baseMaterial) {
        return of(definition, baseMaterial, null);
    }

    public static GunVisualState of(GunDefinition definition, GltfRenderMaterial baseMaterial,
                                    GltfModelCache.BakedGltfModel model) {
        if (definition == null || baseMaterial == null) return EMPTY;
        return new GunVisualState(transparentEntries(definition.transparentNodes(), baseMaterial, model));
    }

    public boolean hasTransparentNodes() {
        return !transparentEntries.isEmpty();
    }

    public List<TransparentEntry> transparentEntries() {
        return transparentEntries;
    }

    public boolean transparent(String boneName, String meshName) {
        for (TransparentEntry entry : transparentEntries) {
            if (entry.matches(boneName, meshName)) {
                return true;
            }
        }
        return false;
    }

    private static List<TransparentEntry> transparentEntries(Map<String, GunDefinition.TransparentNodeSettings> nodes,
                                                             GltfRenderMaterial baseMaterial,
                                                             GltfModelCache.BakedGltfModel model) {
        if (nodes == null || nodes.isEmpty()) return List.of();
        Map<GltfRenderMaterial, List<String>> grouped = new LinkedHashMap<>();
        for (Map.Entry<String, GunDefinition.TransparentNodeSettings> entry : nodes.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) continue;
            GunDefinition.TransparentNodeSettings settings = entry.getValue();
            if (settings == null || settings.alpha() <= 0.0F) continue;
            GltfRenderMaterial material = baseMaterial.forTransparentNode(settings);
            grouped.computeIfAbsent(material, ignored -> new ArrayList<>()).add(entry.getKey());
        }
        if (grouped.isEmpty()) return List.of();
        return grouped.entrySet().stream()
                .map(entry -> TransparentEntry.compiled(List.copyOf(entry.getValue()), entry.getKey(), model))
                .toList();
    }

    public record TransparentEntry(List<String> nodeNames, GltfRenderMaterial material,
                                   GltfRenderMaterial vanillaMaterial,
                                   Set<String> matchedMeshNames,
                                   boolean compiled) {
        public TransparentEntry(List<String> nodeNames, GltfRenderMaterial material) {
            this(nodeNames, material, material == null ? null : material.forShaderPack(false), Set.of(), false);
        }

        private static TransparentEntry compiled(List<String> nodeNames, GltfRenderMaterial material,
                                                 GltfModelCache.BakedGltfModel model) {
            if (model == null) return new TransparentEntry(nodeNames, material);
            java.util.LinkedHashSet<String> matched = new java.util.LinkedHashSet<>();
            for (String nodeName : nodeNames) {
                matched.addAll(model.nodePathMatch(nodeName).meshNames());
            }
            return new TransparentEntry(nodeNames, material,
                    material == null ? null : material.forShaderPack(false), Set.copyOf(matched), true);
        }

        public GltfRenderMaterial material(boolean shaderPackInUse) {
            return shaderPackInUse ? material : vanillaMaterial;
        }

        public boolean matches(String boneName, String meshName) {
            return TransparentNodeMatcher.matches(boneName, meshName, nodeNames, matchedMeshNames, compiled);
        }
    }
}
