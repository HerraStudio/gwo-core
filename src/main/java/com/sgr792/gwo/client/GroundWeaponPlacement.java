package com.sgr792.gwo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.client.animation.AnimationPose;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.client.render.context.GunRenderObject;
import com.sgr792.gwo.client.render.context.ModuleRenderInstance;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Ground-only clearance; geometry is measured once per cached weapon/module configuration. */
public final class GroundWeaponPlacement {
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();
    private static final Map<GunRenderObject, Float> CLEARANCE = new WeakHashMap<>();

    private GroundWeaponPlacement() {}

    public static Scope push(PoseStack poses, float bob) {
        Scope scope = new Scope(CURRENT.get(), new Matrix4f(poses.last().pose()).invert(), bob);
        CURRENT.set(scope);
        return scope;
    }

    public static void clear() { CLEARANCE.clear(); }

    static void apply(GunRenderContext context) {
        WorkbenchTableModel.placeGun(context);
        Scope scope = CURRENT.get();
        if (scope == null || context.displayContext() != ItemDisplayContext.GROUND) return;
        Matrix4f relative = new Matrix4f(scope.parentInverse).mul(context.poseStack().last().pose());
        if (!relative.isFinite() || Math.abs(relative.determinant()) < 1.0E-12F) return;
        float lift = CLEARANCE.computeIfAbsent(context.renderObject(), ignored -> {
            float minimum = minimum(context, relative);
            return requiredLift(minimum, scope.bob);
        });
        if (lift <= 0.0F) return;
        Vector3f local = localLift(relative, lift);
        context.poseStack().translate(local.x, local.y, local.z);
    }

    static float requiredLift(float minimum, float bob) {
        return Float.isFinite(minimum) ? Math.max(0.0F, 0.02F - (minimum - bob)) : 0.0F;
    }

    static Vector3f localLift(Matrix4f relative, float lift) {
        return new Matrix4f(relative).invert().transformDirection(new Vector3f(0, lift, 0));
    }

    private static float minimum(GunRenderContext context, Matrix4f relative) {
        var visibility = visibility(context, context.model());
        float min = minimum(context.model(), relative, context.poseSampler()::global,
                bone -> !GunBoneVisibilityPolicy.hiddenBone(bone, visibility));
        var plan = context.moduleRenderPlan();
        for (int i = 0; i < plan.instances().size(); i++) {
            ModuleRenderInstance instance = plan.instances().get(i);
            Matrix4f attachment = plan.resolveNodePoseMatrix(i, context.poseSampler()::global);
            if (attachment == null) continue;
            var moduleVisibility = visibility(context, instance.model());
            min = Math.min(min, minimum(instance.model(), new Matrix4f(relative).mul(attachment),
                    instance.compiledModel()::nodeGlobal,
                    bone -> GunModuleRenderer.moduleBoneVisible(instance.unit(), instance.module(),
                            instance.visualState(), context, bone, moduleVisibility, false)));
        }
        return min;
    }

    private static GunBoneVisibilityPolicy.VisibilityContext visibility(
            GunRenderContext context, GltfModelCache.BakedGltfModel model) {
        JmeBonePoseSampler sampler = model == context.model() ? context.poseSampler()
                : JmeBonePoseSampler.create(model, AnimationPose.bindPose(model));
        return new GunBoneVisibilityPolicy.VisibilityContext(context.definition().animationVisibility(),
                context.definition().gunBoneVisibility(),
                GunBoneVisibilityPolicy.occupiedSlots(context.moduleSnapshot()), context.slotVisibilityState(),
                model, null, Integer.MAX_VALUE, context.pose(), sampler, new HashMap<>(), false);
    }

    private static float minimum(GltfModelCache.BakedGltfModel model, Matrix4f relative,
                                 Function<String, Matrix4f> bones, Predicate<String> visible) {
        if (model == null || model.boneMeshModel() == null) return Float.POSITIVE_INFINITY;
        float min = Float.POSITIVE_INFINITY;
        Vector3f point = new Vector3f();
        for (var segment : model.boneMeshModel().renderableSegments()) {
            if (!visible.test(segment.boneName())) continue;
            Matrix4f bone = bones.apply(segment.boneName());
            if (bone == null) continue;
            Matrix4f transform = new Matrix4f(relative).mul(bone);
            for (var vertex : segment.vertices()) {
                transform.transformPosition(point.set(vertex.x(), vertex.y(), vertex.z()));
                if (point.isFinite()) min = Math.min(min, point.y);
            }
        }
        return min;
    }

    public static final class Scope implements AutoCloseable {
        private final Scope previous;
        private final Matrix4f parentInverse;
        private final float bob;
        private Scope(Scope previous, Matrix4f parentInverse, float bob) {
            this.previous = previous;
            this.parentInverse = parentInverse;
            this.bob = bob;
        }
        @Override public void close() {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }
}
