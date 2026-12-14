package com.sgr792.gwo.client.render.context;

import java.util.List;
import java.util.Map;

public record ModuleRenderGraph(
        List<ModuleRenderNode> roots,
        List<ModuleRenderNode> renderNodes,
        List<ModuleRenderNode> transparentNodes,
        Map<String, List<ModuleRenderNode>> childrenByNode,
        Map<String, ModuleRenderNode> nodesById,
        Map<String, List<ModuleRenderNode>> nodesBySlot,
        Map<String, List<ModuleRenderNode>> nodesByType) {
    public static final ModuleRenderGraph EMPTY = new ModuleRenderGraph(List.of(), List.of(), List.of(),
            Map.of(), Map.of(), Map.of(), Map.of());

    public ModuleRenderGraph(List<ModuleRenderNode> roots,
                             List<ModuleRenderNode> renderNodes,
                             Map<String, List<ModuleRenderNode>> childrenByNode) {
        this(roots, renderNodes, transparentNodes(renderNodes), childrenByNode, indexNodes(renderNodes),
                indexBySlot(renderNodes), indexByType(renderNodes));
    }

    public ModuleRenderGraph {
        roots = roots == null ? List.of() : List.copyOf(roots);
        renderNodes = renderNodes == null ? List.of() : List.copyOf(renderNodes);
        transparentNodes = transparentNodes == null ? List.of() : List.copyOf(transparentNodes);
        childrenByNode = childrenByNode == null ? Map.of()
                : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(childrenByNode));
        nodesById = nodesById == null ? Map.of()
                : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(nodesById));
        nodesBySlot = immutableListMap(nodesBySlot);
        nodesByType = immutableListMap(nodesByType);
    }

    public List<ModuleRenderNode> opaqueNodes() {
        return renderNodes;
    }

    public List<ModuleRenderNode> children(String nodeId) {
        if (nodeId == null || nodeId.isBlank()) return List.of();
        return childrenByNode.getOrDefault(nodeId, List.of());
    }

    public ModuleRenderNode node(String nodeId) {
        if (nodeId == null || nodeId.isBlank()) return null;
        return nodesById.get(nodeId);
    }

    public List<ModuleRenderNode> nodesForSlot(String slot) {
        if (slot == null || slot.isBlank()) return List.of();
        return nodesBySlot.getOrDefault(normalize(slot), List.of());
    }

    public List<ModuleRenderNode> nodesForType(String type) {
        if (type == null || type.isBlank()) return List.of();
        return nodesByType.getOrDefault(normalize(type), List.of());
    }

    public List<String> nodeIds() {
        return List.copyOf(nodesById.keySet());
    }

    public int entryCount() {
        return renderNodes.size();
    }

    public boolean empty() {
        return renderNodes.isEmpty();
    }

    private static Map<String, ModuleRenderNode> indexNodes(List<ModuleRenderNode> renderNodes) {
        if (renderNodes == null || renderNodes.isEmpty()) return Map.of();
        java.util.LinkedHashMap<String, ModuleRenderNode> nodes = new java.util.LinkedHashMap<>();
        for (ModuleRenderNode node : renderNodes) {
            if (node == null || node.nodeId().isBlank()) continue;
            nodes.putIfAbsent(node.nodeId(), node);
        }
        return nodes;
    }

    private static Map<String, List<ModuleRenderNode>> indexBySlot(List<ModuleRenderNode> renderNodes) {
        return indexBy(renderNodes, true);
    }

    private static Map<String, List<ModuleRenderNode>> indexByType(List<ModuleRenderNode> renderNodes) {
        return indexBy(renderNodes, false);
    }

    private static Map<String, List<ModuleRenderNode>> indexBy(List<ModuleRenderNode> renderNodes, boolean slot) {
        if (renderNodes == null || renderNodes.isEmpty()) return Map.of();
        java.util.LinkedHashMap<String, java.util.ArrayList<ModuleRenderNode>> mutable = new java.util.LinkedHashMap<>();
        for (ModuleRenderNode node : renderNodes) {
            if (node == null) continue;
            String key = normalize(slot ? node.slot() : node.type());
            if (key.isBlank()) continue;
            mutable.computeIfAbsent(key, ignored -> new java.util.ArrayList<>()).add(node);
        }
        java.util.LinkedHashMap<String, List<ModuleRenderNode>> indexed = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, java.util.ArrayList<ModuleRenderNode>> entry : mutable.entrySet()) {
            indexed.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return indexed;
    }

    private static Map<String, List<ModuleRenderNode>> immutableListMap(Map<String, List<ModuleRenderNode>> source) {
        if (source == null || source.isEmpty()) return Map.of();
        java.util.LinkedHashMap<String, List<ModuleRenderNode>> copy = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, List<ModuleRenderNode>> entry : source.entrySet()) {
            copy.put(entry.getKey(), entry.getValue() == null ? List.of() : List.copyOf(entry.getValue()));
        }
        return java.util.Collections.unmodifiableMap(copy);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static List<ModuleRenderNode> transparentNodes(List<ModuleRenderNode> renderNodes) {
        if (renderNodes == null || renderNodes.isEmpty()) return List.of();
        java.util.ArrayList<ModuleRenderNode> transparent = new java.util.ArrayList<>();
        for (ModuleRenderNode node : renderNodes) {
            if (node == null || node.instance() == null || node.instance().modularModel() == null) continue;
            if (node.instance().modularModel().hasTransparentNodes()) {
                transparent.add(node);
            }
        }
        return List.copyOf(transparent);
    }
}
