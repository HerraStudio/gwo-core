package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.arm.FirstPersonArmRenderState;
import com.sgr792.gwo.client.arm.FirstPersonPlayerArmRenderer;
import org.joml.Matrix4f;
public final class ArmsRenderNode {
    private final FirstPersonArmRenderState state;
    private String preparedSignature = "";
    private FirstPersonPlayerArmRenderer.HolderOverride holderOverride =
            FirstPersonPlayerArmRenderer.HolderOverride.EMPTY;

    public ArmsRenderNode() {
        this(new FirstPersonArmRenderState());
    }

    private ArmsRenderNode(FirstPersonArmRenderState state) {
        this.state = state == null ? new FirstPersonArmRenderState() : state;
    }

    public FirstPersonArmRenderState state() {
        return state;
    }

    public boolean record(GunRenderSession session) {
        if (session == null || session.renderContext() == null) return false;
        prepare(session);
        PoseFrameView.Lease poseLease = session.poseViewLease();
        return FirstPersonPlayerArmRenderer.record(state, session.stack(), session.definition(), session.model(),
                session.animationSet(), poseLease == null ? null : poseLease.owner().animationSnapshot(),
                poseLease == null ? null : poseLease.update(), session.poseSampler(),
                session.renderContext().displayContext(),
                session.moduleSnapshot(),
                holderOverride, new FirstPersonPlayerArmRenderer.HolderResolver() {
                @Override public Matrix4f resolve(String boneName, String preferredNodeId, boolean markerSpace) {
                    ModuleRenderPlan.ResolvedMarker marker = session.resolveModuleFirstMarker(
                            boneName, preferredNodeId, markerSpace);
                    return marker == null ? null : marker.matrix();
                }
                @Override public FirstPersonPlayerArmRenderer.NativeHolder nativeHolder(String bone, String preferredNode) {
                    ModuleRenderPlan plan = session.moduleRenderPlan();
                    if (plan == null) return null;
                    var candidates = new java.util.ArrayList<ModuleRenderInstance>();
                    ModuleRenderInstance preferred = plan.instance(preferredNode);
                    if (preferred != null) candidates.add(preferred);
                    for (var instance : plan.instances()) if (instance != preferred) candidates.add(instance);
                    for (var instance : candidates) {
                        if (!instance.compiledModel().nodeNames().contains(bone)) continue;
                        Matrix4f root = plan.resolveNodePoseMatrix(plan.instanceIndex(instance.unit().nodeId()),
                                RenderGraphMarkerResolver.rootResolver(session.poseSampler(), true));
                        if (root == null) continue;
                        if (instance.model().hasNativePose()) {
                            var rest = com.sgr792.gwo.client.render.gpu.NativeModelDraw.get(instance.model()).restPose();
                            return new FirstPersonPlayerArmRenderer.NativeHolder(rest, new Matrix4f(root), bone);
                        }
                        Matrix4f local = instance.compiledModel().markerMatrix(bone, false);
                        if (local != null) return new FirstPersonPlayerArmRenderer.NativeHolder(session.poseSampler().nativePose(),
                                new Matrix4f(root).mul(local), "");
                    }
                    return null;
                }
                });
    }

    private void prepare(GunRenderSession session) {
        if (session == null) {
            preparedSignature = "";
            holderOverride = FirstPersonPlayerArmRenderer.HolderOverride.EMPTY;
            return;
        }
        String signature = signature(session);
        if (preparedSignature.equals(signature)) {
            return;
        }
        preparedSignature = signature;
        holderOverride = FirstPersonPlayerArmRenderer.resolveModuleHolderOverride(session.definition(),
                session.moduleSnapshot());
    }

    private static String signature(GunRenderSession session) {
        String definitionId = session.definition() == null
                ? "" : Integer.toHexString(System.identityHashCode(session.definition()));
        String snapshotSignature = session.moduleSnapshot() == null ? "" : session.moduleSnapshot().signature();
        return definitionId + "|" + snapshotSignature;
    }
}
