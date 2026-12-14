package com.sgr792.gwo.client.render.context;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.joml.Matrix4f;

public record ModuleRenderNode(ModuleRenderInstance instance,
                               String parentNodeId,
                               int parentBoneIndex,
                               Matrix4f localTransform,
                               List<ModuleRenderNode> children) {
    public ModuleRenderNode {
        parentNodeId = parentNodeId == null ? "" : parentNodeId;
        localTransform = localTransform == null ? new Matrix4f() : new Matrix4f(localTransform);
        children = children == null ? List.of() : List.copyOf(children);
    }

    public ModuleRenderNode(ModuleRenderInstance instance, List<ModuleRenderNode> children) {
        this(instance, "", -1, new Matrix4f(), children);
    }

    public String nodeId() {
        return instance == null || instance.unit() == null ? "" : instance.unit().nodeId();
    }

    public String slot() {
        if (instance == null || instance.unit() == null) return "";
        String slot = instance.unit().slotName();
        if (slot != null && !slot.isBlank()) return slot;
        return instance.module() == null ? "" : instance.module().slot();
    }

    public String type() {
        if (instance == null || instance.unit() == null) return "";
        String type = instance.unit().type();
        if (type != null && !type.isBlank()) return type;
        return instance.module() == null ? "" : instance.module().type();
    }

    public void dfsTravel(Consumer<ModuleRenderNode> visitor) {
        if (visitor == null) return;
        visitor.accept(this);
        for (ModuleRenderNode child : children) {
            child.dfsTravel(visitor);
        }
    }

    public List<ModuleRenderNode> depthFirst() {
        ArrayList<ModuleRenderNode> nodes = new ArrayList<>();
        dfsTravel(nodes::add);
        return List.copyOf(nodes);
    }
}
