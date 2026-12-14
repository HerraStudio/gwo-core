package com.sgr792.gwo.client;

import static com.sgr792.gwo.client.render.context.GunDisplayContext.isThirdPerson;

import com.sgr792.gwo.client.animation.AnimationPose;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.client.render.context.ModuleBonePose;
import com.sgr792.gwo.client.render.context.ModuleRenderPlan;
import com.sgr792.gwo.client.render.context.ModuleRenderInstance;
import com.sgr792.gwo.client.render.charm.CharmPhysicsManager;
import com.sgr792.gwo.client.sight.HybridSightAnimator;
import com.sgr792.gwo.client.thirdperson.ThirdPersonRenderOwner;
import com.sgr792.gwo.client.thirdperson.ThirdPersonAnimationLod;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.modular.ModuleTree;
import com.sgr792.gwo.modular.HybridSightState;
import java.util.Map;
import java.util.function.Function;
import org.joml.Matrix4f;

/** Resolves attachment animation, hybrid mechanics and charm poses before drawing. */
final class ModulePoseResolver {
    private static final Matrix4f IDENTITY_MATRIX = new Matrix4f();

    private ModulePoseResolver() {}

    static Function<String, Matrix4f> moduleRootRenderResolver(GunRenderContext renderContext, boolean modifyScreenRender) {
        return renderContext.moduleFrame().resolve(modifyScreenRender, renderContext.statusCache(),
                (receiverResolver, anchorNode) -> animatedModuleMarker(
                        renderContext, receiverResolver, anchorNode, modifyScreenRender));
    }

    private static Matrix4f animatedModuleMarker(GunRenderContext renderContext,
                                                  Function<String, Matrix4f> receiverResolver,
                                                  String anchorNode, boolean modifyScreenRender) {
        ModuleRenderPlan plan = renderContext.moduleRenderPlan();
        if (plan == null || plan.empty()) return null;
        for (ModuleRenderInstance instance : plan.instances()) {
            GunDefinition.ModuleDefinition module = instance.module();
            if (module == null || !Boolean.parseBoolean(
                    module.states().getOrDefault("follow_gun_animation", "false"))) continue;
            GltfModelCache.BakedGltfModel model = instance.model();
            String local = instance.modelMarker(anchorNode);
            if (model == null || model.isEmpty() || !instance.includesModelPart(local)) continue;
            if (model.hasNativePose() ? !instance.modularModel().compiledModel().hasMarker(local)
                    : model.nodeInfo(local) == null) continue;
            ModuleRenderPlan.ResolvedNodePose graphPose = plan.resolveNodePose(
                    instance.unit().nodeId(), receiverResolver);
            if (graphPose == null) continue;
            ModuleBonePose bonePose = moduleAnimationPose(instance.unit(), module, model,
                    graphPose.matrix(), renderContext, modifyScreenRender);
            if (bonePose == null) continue;
            Matrix4f marker = bonePose.markerGlobal(local);
            if (marker != null) return new Matrix4f(graphPose.matrix()).mul(marker);
        }
        return null;
    }

    static ModuleBonePose moduleAnimationPose(ModuleTree.Unit unit,
                                                       GunDefinition.ModuleDefinition module,
                                                       GltfModelCache.BakedGltfModel model,
                                                       Matrix4f graphPose,
                                                       GunRenderContext renderContext, boolean modifyScreenRender) {
        if (module == null || model == null || renderContext == null) return null;
        boolean followGunAnimation = Boolean.parseBoolean(
                module.states().getOrDefault("follow_gun_animation", "false"));
        HybridSightAnimator.Sample hybrid = ModuleOpticalPolicy.hybridSample(module, renderContext);
        var physics = CharmPhysicsManager.sample(unit, module, model, graphPose,
                renderContext, modifyScreenRender);
        Map<String, Matrix4f> physicsGlobals = physics.globals();
        if (!followGunAnimation && hybrid == null && physicsGlobals.isEmpty() && physics.nativePose() == null) return null;
        // Physics depends on the graph root. Only reuse root-independent animation within this draw.
        ModuleRenderPlan plan = renderContext.moduleRenderPlan();
        if (plan != null && unit != null && renderContext.firstPerson()
                && physicsGlobals.isEmpty() && physics.nativePose() == null) {
            int index = plan.instanceIndex(unit.nodeId());
            ModuleRenderInstance instance = plan.instance(index);
            if (instance != null && instance.module() == module && instance.model() == model) {
                var frame = renderContext.moduleFrame();
                var existing = frame.pose(modifyScreenRender, index);
                if (existing != null) return existing;
                return frame.storePose(modifyScreenRender, plan.instances().size(), index,
                        samplePose(module, model, renderContext, followGunAnimation, hybrid, physics));
            }
        }
        return samplePose(module, model, renderContext, followGunAnimation, hybrid, physics);
    }

    private static ModuleBonePose samplePose(GunDefinition.ModuleDefinition module,
                                              GltfModelCache.BakedGltfModel model,
                                              GunRenderContext renderContext, boolean followGunAnimation,
                                              HybridSightAnimator.Sample hybrid, CharmPhysicsManager.Sample physics) {
        Map<String, Matrix4f> physicsGlobals = physics.globals();
        // The receiver and magazine now have separate armatures. Retarget the already-published
        // gun pose so the attachment receives the exact same action and static layers, including
        // the ammo-dependent bullet_additive sample. Re-resolving a module pose from global
        // channels loses the stack's ammo/capacity view and leaves j_mag_follower at its inspect
        // clip position. The refit preview is also safe because its published pose is isolated.
        JmeBonePoseSampler sampler = null;
        if (followGunAnimation) {
            AnimationPose gunPose = renderContext.pose();
            AnimationPose modulePose = gunPose == null
                    ? new AnimationPose(model, null, 0.0F)
                    : gunPose.retargetView(model, module.states().getOrDefault("animation_bone_suffix", ""),
                            module.states().getOrDefault("animation_root_node", ""));
            if (renderContext.poseSampler() != null && renderContext.poseSampler().frozen()) {
                sampler = renderContext.poseSampler().frozenAttachment(model, modulePose);
            } else if (model.hasNativePose()) {
                if (renderContext.poseSampler() == null || gunPose == null)
                    throw new IllegalStateException("Native module requires a published gun pose owner");
                sampler = renderContext.poseSampler().nativeAttachment(model, modulePose);
            } else sampler = isThirdPerson(renderContext.displayContext())
                    && ThirdPersonRenderOwner.currentEntity() != null
                    ? ThirdPersonAnimationLod.sampler("module:" + module.id(),
                    ThirdPersonRenderOwner.currentEntity(), GunData.identityId(renderContext.stack()),
                    model, modulePose)
                    : JmeBonePoseSampler.createLazy(model, modulePose);
        }
        Matrix4f anchorCorrection = new Matrix4f();
        String anchorNode = module.states().getOrDefault("animation_root_node",
                module.states().getOrDefault("model_anchor_node", ""));
        if (sampler != null && !anchorNode.isBlank()) {
            boolean nativePose = sampler.nativeBacked();
            Matrix4f animatedAnchor = nativePose
                    ? com.sgr792.gwo.client.render.context.NativeMarkerResolver.resolve(sampler.nativePose(), anchorNode, false, false)
                    : sampler.hasBone(anchorNode) ? sampler.global(anchorNode) : null;
            if (animatedAnchor != null && Math.abs(animatedAnchor.determinant()) > 1.0E-8F) {
                Matrix4f bind = nativePose
                        ? com.sgr792.gwo.client.render.context.NativeMarkerResolver.resolve(sampler.nativePose(), anchorNode, false, true)
                        : sampler.bindGlobal(anchorNode);
                anchorCorrection.set(bind).mul(new Matrix4f(animatedAnchor).invert());
            }
        }
        boolean flips = hybrid != null && HybridSightState.mode(module) == HybridSightState.Mode.FLIP;
        String hybridBone = flips ? HybridSightState.flipBone(module) : "";
        float hybridRadians = !flips ? 0.0F : (float) Math.toRadians(
                HybridSightState.flipDegrees(module) * hybrid.flippedWeight());
        String hybridAxis = hybrid == null ? "+x" : HybridSightState.flipAxis(module);
        return new ModuleBonePose(model, sampler, anchorCorrection,
                hybridBone, hybridAxis, hybridRadians, physicsGlobals, physics.nativePose());
    }

    static Matrix4f moduleBoneGlobal(GltfModelCache.BakedGltfModel model,
                                              ModuleBonePose moduleBonePose,
                                              String boneName) {
        if (moduleBonePose != null) return moduleBonePose.global(boneName);
        GltfModelCache.NodeInfo info = model == null ? null : model.nodeInfo(boneName);
        return info == null ? IDENTITY_MATRIX : info.globalTransform();
    }

}
