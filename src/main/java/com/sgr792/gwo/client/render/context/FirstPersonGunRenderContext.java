package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.render.command.RenderCommandQueue;
import com.sgr792.gwo.client.render.command.RenderCommand;
import com.sgr792.gwo.client.render.command.RenderCommandPass;
import com.sgr792.gwo.client.runtime.ClientModuleTreeCache;
import java.util.function.Consumer;

public record FirstPersonGunRenderContext(
        ModularRenderModel modularModel,
        CompiledGltfRenderModel gunModel,
        ModuleRenderPlan moduleRenderPlan,
        ClientModuleTreeCache.Snapshot moduleSnapshot,
        GunVisualState visualState,
        GunSlotVisibilityState slotVisibilityState,
        ArmsRenderNode armsRenderNode,
        FirstPersonRenderGraph renderGraph,
        GunRenderObject.RenderObjectIdentity renderObjectIdentity,
        RenderCommandQueue commandQueue) {
    public FirstPersonGunRenderContext {
        modularModel = modularModel == null ? ModularRenderModel.EMPTY : modularModel;
        gunModel = gunModel == null ? modularModel.compiledModel() : gunModel;
        moduleRenderPlan = moduleRenderPlan == null ? ModuleRenderPlan.EMPTY : moduleRenderPlan;
        moduleSnapshot = moduleSnapshot == null ? ClientModuleTreeCache.Snapshot.of("", java.util.List.of()) : moduleSnapshot;
        visualState = visualState == null ? GunVisualState.EMPTY : visualState;
        slotVisibilityState = slotVisibilityState == null ? GunSlotVisibilityState.EMPTY : slotVisibilityState;
        armsRenderNode = armsRenderNode == null ? new ArmsRenderNode() : armsRenderNode;
        renderGraph = renderGraph == null
                ? new FirstPersonRenderGraph(modularModel, gunModel, moduleRenderPlan, visualState,
                slotVisibilityState, armsRenderNode, FirstPersonFxGraphNode.INSTANCE)
                : renderGraph;
        renderObjectIdentity = renderObjectIdentity == null ? GunRenderObject.EMPTY_IDENTITY : renderObjectIdentity;
        commandQueue = commandQueue == null ? new RenderCommandQueue() : commandQueue;
    }

    public FirstPersonGunRenderContext(ModularRenderModel modularModel,
                                       ModuleRenderPlan moduleRenderPlan,
                                       ClientModuleTreeCache.Snapshot moduleSnapshot,
                                       GunVisualState visualState,
                                       GunSlotVisibilityState slotVisibilityState) {
        this(modularModel, moduleRenderPlan, moduleSnapshot, visualState, slotVisibilityState,
                GunRenderObject.EMPTY_IDENTITY);
    }

    public FirstPersonGunRenderContext(ModularRenderModel modularModel,
                                       ModuleRenderPlan moduleRenderPlan,
                                       ClientModuleTreeCache.Snapshot moduleSnapshot,
                                       GunVisualState visualState,
                                       GunSlotVisibilityState slotVisibilityState,
                                       GunRenderObject.RenderObjectIdentity renderObjectIdentity) {
        this(modularModel, modularModel == null ? CompiledGltfRenderModel.EMPTY : modularModel.compiledModel(),
                moduleRenderPlan, moduleSnapshot, visualState, slotVisibilityState,
                new ArmsRenderNode(), null, renderObjectIdentity, new RenderCommandQueue());
    }

    public FirstPersonGunRenderContext(CompiledGltfRenderModel gunModel,
                                       ModuleRenderPlan moduleRenderPlan,
                                       ClientModuleTreeCache.Snapshot moduleSnapshot,
                                       GunVisualState visualState,
                                       GunSlotVisibilityState slotVisibilityState) {
        this(ModularRenderModel.EMPTY, gunModel, moduleRenderPlan, moduleSnapshot, visualState, slotVisibilityState,
                new ArmsRenderNode(), null, GunRenderObject.EMPTY_IDENTITY, new RenderCommandQueue());
    }

    public FirstPersonGunRenderContext(CompiledGltfRenderModel gunModel,
                                       ModuleRenderPlan moduleRenderPlan,
                                       ClientModuleTreeCache.Snapshot moduleSnapshot,
                                       GunVisualState visualState,
                                       GunSlotVisibilityState slotVisibilityState,
                                       ArmsRenderNode armsRenderNode) {
        this(ModularRenderModel.EMPTY, gunModel, moduleRenderPlan, moduleSnapshot, visualState, slotVisibilityState,
                armsRenderNode, null, GunRenderObject.EMPTY_IDENTITY, new RenderCommandQueue());
    }

    public boolean hasModules() {
        return renderGraph.hasModules();
    }

    public boolean collectArmsCommand(Runnable action) {
        return collectArmsCommands(false, action, null);
    }

    public boolean collectArmsCommands(boolean hasTransparentPass, Runnable opaqueAction,
                                       Runnable transparentAction) {
        return collectArmsCommands(null, hasTransparentPass, opaqueAction, transparentAction);
    }

    public boolean collectArmsCommands(PoseFrameView.Lease poseViewLease,
                                       boolean hasTransparentPass, Runnable opaqueAction,
                                       Runnable transparentAction) {
        return collectArmsCommands(poseViewLease, hasTransparentPass,
                ignored -> opaqueAction.run(), ignored -> transparentAction.run());
    }

    public boolean collectArmsCommands(PoseFrameView.Lease poseViewLease,
                                       boolean hasTransparentPass,
                                       Consumer<PoseFrameView.Lease> opaqueAction,
                                       Consumer<PoseFrameView.Lease> transparentAction) {
        boolean alreadyCollected = commandQueue.commands(RenderCommandPass.OPAQUE).stream()
                .anyMatch(command -> "arms".equals(command.source()));
        if (alreadyCollected) {
            return false;
        }
        commandQueue.add(RenderCommand.of(RenderCommandPass.OPAQUE, "arms", poseViewLease,
                opaqueAction));
        if (hasTransparentPass) {
            commandQueue.add(RenderCommand.of(RenderCommandPass.TRANSPARENT, "arms_transparent", poseViewLease,
                    transparentAction));
        }
        return true;
    }
}
