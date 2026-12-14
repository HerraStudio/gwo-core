package com.sgr792.gwo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.client.render.context.ModuleBonePose;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.client.model.bone.ModelBounds;
import java.util.ArrayList;
import java.util.List;
import com.sgr792.gwo.content.CreativeContentIndex;
import java.util.HashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Measures the assembled model for placement and picking on the workbench. */
final class WorkbenchPreviewCamera {
    static final float TABLE_YAW = -16f;
    private Object object;
    private final Matrix4f outer = new Matrix4f();
    private List<ModelBounds> parts = List.of();
    private Matrix4f outputPlacement;
    private Vector3f center = new Vector3f();
    private final Vector3f span = new Vector3f(1);

    void beginTable(PoseStack pose) {
        outer.set(pose.last().pose());
        outputPlacement = null;
    }

    void recordOutput(WorkbenchView view) {
        if (outputPlacement != null) view.recordOutput(outputPlacement, parts);
    }

    void applyTable(GunRenderContext context) {
        Matrix4f model = measure(context);
        // Align the longest assembled dimension with the mat and the thinnest with world up.
        Quaternionf q = new Quaternionf();
        boolean alongZ = span.z > span.x && span.z >= span.y;
        boolean alongY = span.y > span.x && span.y > span.z;
        float upright = alongY ? span.x : span.y;
        float depth = alongZ ? span.x : span.z;
        if (upright > depth) q.rotateX((float)Math.PI / 2);
        if (alongZ) q.rotateY((float)Math.PI / 2);
        else if (alongY) q.rotateZ((float)Math.PI / 2);
        float length = switch (CreativeContentIndex.gunCategory(context.definition().creativeCategory())) {
            case "pistol", "melee" -> .38f;
            case "submachine_gun" -> .65f;
            default -> .92f;
        };
        float s = tableScale(Math.max(span.x,Math.max(span.y,span.z)), Math.max(upright,depth),
                Math.min(upright,depth), length);
        Matrix4f placement = new Matrix4f(outer).translate(0, Math.min(upright,depth)*s*.5f, 0)
                .scale(s).rotate(q).translate(-center.x,-center.y,-center.z);
        outputPlacement = placement;
        applyMatrix(context, placement.mul(model, model));
    }

    // The green mat is 15.5 by 11.5 model pixels (16 pixels per block).
    // Fit at the resting angle once so inspecting a model never changes its physical size.
    static float tableScale(float length, float breadth, float thickness, float preferredLength) {
        if (!(length > 0) || !Float.isFinite(length + breadth + thickness)) return 1f;
        double yaw = Math.toRadians(Math.abs(TABLE_YAW));
        double cos = Math.cos(yaw), sin = Math.sin(yaw);
        double scale = Math.min(preferredLength / length,
                .86 / (length*cos + breadth*sin));
        scale = Math.min(scale, .55 / (length*sin + breadth*cos));
        scale = Math.min(scale, .82 / Math.hypot(length,breadth));
        if (thickness > 0) scale = Math.min(scale, .16 / thickness);
        return (float)scale;
    }

    private Matrix4f measure(GunRenderContext context) {
        Matrix4f model = new Matrix4f(outer).invert().mul(context.poseStack().last().pose());
        if (object != context.renderObject()) {
            Bounds bounds = new Bounds();
            collect(context, context.model(), model, context.poseSampler(), context.poseSampler()::global,
                    name -> false, bounds,context.model().hasNativePose()?context.poseSampler().nativePose():null);
            var plan = context.moduleRenderPlan();
            var root = ModulePoseResolver.moduleRootRenderResolver(context, true);
            for (var instance : plan.instances()) {
                var resolved = plan.resolveNodePose(instance.unit().nodeId(), root);
                if (resolved == null || instance.model() == null) continue;
                ModuleBonePose pose = ModulePoseResolver.moduleAnimationPose(instance.unit(), instance.module(),
                        instance.model(), resolved.matrix(), context, true);
                JmeBonePoseSampler sampler = pose == null ? null : pose.sampler();
                Function<String, Matrix4f> globals = pose == null
                        ? name -> instance.model().nodeInfo(name) == null ? new Matrix4f()
                                : instance.model().nodeInfo(name).globalTransform()
                        : pose::global;
                Matrix4f moduleTransform=new Matrix4f(model).mul(resolved.matrix());
                if(instance.model().hasNativePose()&&pose!=null&&sampler!=null)moduleTransform.mul(pose.anchorCorrection());
                collect(context, instance.model(), moduleTransform, sampler, globals,
                        name -> !instance.includesModelPart(name) || instance.visualState().reticleMeshBone(name, instance.model())
                                || instance.visualState().sightLensHideBone(name), bounds,instance.model().hasNativePose()
                                ?pose==null?com.sgr792.gwo.client.render.gpu.NativeModelDraw.get(instance.model()).restPose():pose.nativePose():null);
            }
            if (bounds.valid()) {
                parts = List.copyOf(bounds.parts);
                center = new Vector3f(bounds.min).add(bounds.max).mul(.5f);
                bounds.max.sub(bounds.min, span);
                object = context.renderObject();
            }
        }
        return model;
    }

    private static void applyMatrix(GunRenderContext context, Matrix4f view) {
        var pose = context.poseStack().last();
        pose.pose().set(view);
        // A uniform zoom must not change material brightness.
        view.normal(pose.normal());
        pose.normal().scale(view.getScale(new Vector3f()).x);
    }

    private static void collect(GunRenderContext context, GltfModelCache.BakedGltfModel model,
                                Matrix4f transform, JmeBonePoseSampler sampler,
                                Function<String, Matrix4f> globals, Predicate<String> extraHidden, Bounds bounds,
                                com.sgr792.gwo.media.RuntimePose nativePose) {
        if (sampler == null) sampler = JmeBonePoseSampler.create(model,
                new com.sgr792.gwo.client.animation.AnimationPose(model, null, 0));
        var rules = context.definition().animationVisibility();
        var visibility = new GunBoneVisibilityPolicy.VisibilityContext(rules,
                context.definition().gunBoneVisibility(), GunBoneVisibilityPolicy.occupiedSlots(context.moduleSnapshot()),
                context.slotVisibilityState(), model, null, GunBoneVisibilityPolicy.renderAmmo(context.stack()),
                context.pose(), sampler, new HashMap<>(), false);
        Predicate<String> hidden = name -> extraHidden.test(name)
                || GunBoneVisibilityPolicy.hiddenBone(name, visibility);
        if(model.hasNativePose()){
            float[] envelope=com.sgr792.gwo.client.render.gpu.NativeModelDraw.get(model).previewBounds(nativePose,transform,
                    (bone,mesh)->!hidden.test(bone)&&!hidden.test(mesh));
            if(envelope[0]!=0){bounds.add(new Vector3f(envelope[1],envelope[2],envelope[3]));bounds.add(new Vector3f(envelope[4],envelope[5],envelope[6]));bounds.endPart();}
            return;
        }
        if (model.boneMeshModel() != null) {
            for (var segment : model.boneMeshModel().renderableSegments()) {
                if (hidden.test(segment.boneName()) || hidden.test(segment.meshName())) continue;
                Matrix4f matrix = new Matrix4f(transform).mul(globals.apply(segment.boneName()));
                for (var vertex : segment.vertices()) {
                    bounds.add(matrix.transformPosition(new Vector3f(vertex.x(), vertex.y(), vertex.z())));
                }
                bounds.endPart();
            }
        } else {
            for (var mesh : model.nodeMeshes()) {
                if (hidden.test(mesh.nodeName())) continue;
                var skin = model.skin(mesh.skinIndex());
                var matrices = new HashMap<Integer, Matrix4f>();
                for (var triangle : mesh.triangles()) {
                    for (var v : java.util.List.of(triangle.a(), triangle.b(), triangle.c())) {
                        Vector3f position = new Vector3f(); float weight = 0;
                        if (skin != null) for (int i = 0; i < 4; i++) {
                            int joint = v.joints()[i]; float w = v.weights()[i];
                            if (w <= 0 || joint < 0 || joint >= skin.joints().size()) continue;
                            if (hidden.test(skin.joints().get(joint))) continue;
                            Matrix4f matrix = matrices.computeIfAbsent(joint,
                                    j -> new Matrix4f(globals.apply(skin.joints().get(j))).mul(skin.inverseBindMatrices().get(j)));
                            position.fma(w, matrix.transformPosition(new Vector3f(v.localPosition()))); weight += w;
                        }
                        if (skin != null && weight == 0) continue;
                        if (weight > 0) position.div(weight); else position.set(v.position());
                        bounds.add(transform.transformPosition(position));
                    }
                }
                bounds.endPart();
            }
        }
    }

    private static final class Bounds {
        final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY), max = new Vector3f(Float.NEGATIVE_INFINITY);
        final Vector3f partMin = new Vector3f(Float.POSITIVE_INFINITY), partMax = new Vector3f(Float.NEGATIVE_INFINITY);
        final List<ModelBounds> parts = new ArrayList<>();
        void add(Vector3f p) { if (p.isFinite()) { partMin.min(p); partMax.max(p); } }
        void endPart() {
            if (!partMin.isFinite()) return;
            min.min(partMin);
            max.max(partMax);
            parts.add(new ModelBounds(partMin.x,partMin.y,partMin.z,partMax.x,partMax.y,partMax.z));
            partMin.set(Float.POSITIVE_INFINITY);
            partMax.set(Float.NEGATIVE_INFINITY);
        }
        boolean valid() { return min.isFinite() && max.isFinite(); }
    }
}
