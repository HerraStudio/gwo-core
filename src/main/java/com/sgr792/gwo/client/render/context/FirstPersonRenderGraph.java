package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import java.util.function.Function;
import org.joml.Matrix4f;

public record FirstPersonRenderGraph(
        ModularRenderModel modularModel,
        CompiledGltfRenderModel gunModel,
        ModuleRenderPlan moduleRenderPlan,
        GunVisualState visualState,
        GunSlotVisibilityState slotVisibilityState,
        ArmsRenderNode armsRenderNode,
        FirstPersonFxGraphNode fxGraphNode) {
    public static final FirstPersonRenderGraph EMPTY = new FirstPersonRenderGraph(
            ModularRenderModel.EMPTY,
            CompiledGltfRenderModel.EMPTY,
            ModuleRenderPlan.EMPTY,
            GunVisualState.EMPTY,
            GunSlotVisibilityState.EMPTY,
            new ArmsRenderNode(),
            FirstPersonFxGraphNode.INSTANCE);

    public FirstPersonRenderGraph {
        modularModel = modularModel == null ? ModularRenderModel.EMPTY : modularModel;
        gunModel = gunModel == null ? CompiledGltfRenderModel.EMPTY : gunModel;
        moduleRenderPlan = moduleRenderPlan == null ? ModuleRenderPlan.EMPTY : moduleRenderPlan;
        visualState = visualState == null ? GunVisualState.EMPTY : visualState;
        slotVisibilityState = slotVisibilityState == null ? GunSlotVisibilityState.EMPTY : slotVisibilityState;
        armsRenderNode = armsRenderNode == null ? new ArmsRenderNode() : armsRenderNode;
        fxGraphNode = fxGraphNode == null ? FirstPersonFxGraphNode.INSTANCE : fxGraphNode;
    }

    public FirstPersonRenderGraph(CompiledGltfRenderModel gunModel,
                                  ModuleRenderPlan moduleRenderPlan,
                                  GunVisualState visualState,
                                  GunSlotVisibilityState slotVisibilityState,
                                  ArmsRenderNode armsRenderNode,
                                  FirstPersonFxGraphNode fxGraphNode) {
        this(ModularRenderModel.EMPTY, gunModel, moduleRenderPlan, visualState, slotVisibilityState,
                armsRenderNode, fxGraphNode);
    }

    public boolean hasModules() {
        return !moduleRenderPlan.empty();
    }

    public boolean recordFirstPerson(GunRenderSession session) {
        return armsRenderNode.record(session);
    }

    public void captureFirstPersonFx(GunRenderSession session) {
        fxGraphNode.capture(session);
    }

    public void renderFirstPersonFx(GunRenderSession session, Matrix4f firstPersonGunPose) {
        fxGraphNode.render(session, firstPersonGunPose);
    }

    public ModuleRenderPlan.ResolvedMarker resolveMarker(JmeBonePoseSampler sampler,
                                                         String boneName,
                                                         String preferredNodeId,
                                                         boolean markerSpace) {
        return resolveMarkerInternal(sampler, boneName, preferredNodeId, markerSpace, false);
    }

    public ModuleRenderPlan.ResolvedMarker resolveMarkerModuleFirst(JmeBonePoseSampler sampler,
                                                                    String boneName,
                                                                    String preferredNodeId,
                                                                    boolean markerSpace) {
        return resolveMarkerInternal(sampler, boneName, preferredNodeId, markerSpace, true);
    }

    private ModuleRenderPlan.ResolvedMarker resolveMarkerInternal(JmeBonePoseSampler sampler,
                                                                  String boneName,
                                                                  String preferredNodeId,
                                                                  boolean markerSpace,
                                                                  boolean moduleFirst) {
        if (boneName == null || boneName.isBlank()) return profileMarkerOutcome(null);
        Function<String, Matrix4f> moduleAnchorResolver = RenderGraphMarkerResolver.rootResolver(modularModel,
                sampler, true);
        Function<String, Matrix4f> directRootResolver = RenderGraphMarkerResolver.rootResolver(modularModel,
                sampler, markerSpace);
        if (!moduleFirst) {
            Matrix4f root = directRootResolver.apply(boneName);
            if (root != null) {
                return profileMarkerOutcome(new ModuleRenderPlan.ResolvedMarker(
                        boneName, null, null, root, true, rootBoneIndex(boneName)));
            }
        }
        if (!moduleRenderPlan.empty()) {
            ModuleRenderPlan.ResolvedMarker resolved = moduleRenderPlan
                    .resolveModuleMarkerOnly(boneName, preferredNodeId, markerSpace, moduleAnchorResolver);
            if (resolved != null) {
                return profileMarkerOutcome(resolved);
            }
        }
        Matrix4f root = directRootResolver.apply(boneName);
        return profileMarkerOutcome(root == null ? null : new ModuleRenderPlan.ResolvedMarker(
                boneName, null, null, root, true, rootBoneIndex(boneName)));
    }

    private static ModuleRenderPlan.ResolvedMarker profileMarkerOutcome(
            ModuleRenderPlan.ResolvedMarker resolved) {

        return resolved;
    }

    private int rootBoneIndex(String boneName) {
        if (boneName == null || boneName.isBlank()) return -1;
        int markerIndex = modularModel.markerIndex().indexOf(boneName);
        return markerIndex >= 0 ? markerIndex : modularModel.boneIndex().indexOf(boneName);
    }
}
