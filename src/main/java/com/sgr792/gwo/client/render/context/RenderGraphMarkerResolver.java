package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.client.runtime.RuntimeBoneRenderStatus;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.ModuleTree;
import java.util.function.Function;
import org.joml.Matrix4f;

public final class RenderGraphMarkerResolver {
    private RenderGraphMarkerResolver() {
    }

    public static ModuleRenderPlan.ResolvedMarker resolve(FirstPersonGunRenderContext context,
                                                          JmeBonePoseSampler sampler,
                                                          String boneName,
                                                          String preferredNodeId,
                                                          boolean markerSpace) {
        return resolve(context, sampler, boneName, preferredNodeId, markerSpace, false);
    }

    public static ModuleRenderPlan.ResolvedMarker resolveModuleFirst(FirstPersonGunRenderContext context,
                                                                     JmeBonePoseSampler sampler,
                                                                     String boneName,
                                                                     String preferredNodeId,
                                                                     boolean markerSpace) {
        return resolve(context, sampler, boneName, preferredNodeId, markerSpace, true);
    }

    public static ResolvedMarker resolveIndexed(FirstPersonGunRenderContext context,
                                                JmeBonePoseSampler sampler,
                                                String boneName,
                                                String preferredNodeId,
                                                boolean markerSpace) {
        return resolveIndexed(context, sampler, boneName, preferredNodeId, markerSpace, null, null);
    }

    public static ResolvedMarker resolveIndexed(FirstPersonGunRenderContext context,
                                                JmeBonePoseSampler sampler,
                                                String boneName,
                                                String preferredNodeId,
                                                boolean markerSpace,
                                                Matrix4f cameraTransform,
                                                Matrix4f worldTransform) {
        return toIndexed(context, sampler,
                resolve(context, sampler, boneName, preferredNodeId, markerSpace, false),
                cameraTransform, worldTransform);
    }

    public static ResolvedMarker resolveIndexedModuleFirst(FirstPersonGunRenderContext context,
                                                           JmeBonePoseSampler sampler,
                                                           String boneName,
                                                           String preferredNodeId,
                                                           boolean markerSpace) {
        return toIndexed(context, sampler, resolve(context, sampler, boneName, preferredNodeId, markerSpace, true),
                null, null);
    }

    private static ModuleRenderPlan.ResolvedMarker resolve(FirstPersonGunRenderContext context,
                                                           JmeBonePoseSampler sampler,
                                                           String boneName,
                                                           String preferredNodeId,
                                                           boolean markerSpace,
                                                           boolean moduleFirst) {
        if (boneName == null || boneName.isBlank()) return null;
        if (context != null && context.renderGraph() != null) {
            return moduleFirst
                    ? context.renderGraph().resolveMarkerModuleFirst(sampler, boneName, preferredNodeId, markerSpace)
                    : context.renderGraph().resolveMarker(sampler, boneName, preferredNodeId, markerSpace);
        }
        Function<String, Matrix4f> directRootResolver = rootResolver(context == null ? null : context.modularModel(),
                sampler, markerSpace);
        Matrix4f root = directRootResolver.apply(boneName);
        return root == null ? null : new ModuleRenderPlan.ResolvedMarker(boneName, null, null, root, true,
                rootBoneIndex(context == null ? null : context.modularModel(), boneName));
    }

    private static ResolvedMarker toIndexed(FirstPersonGunRenderContext context,
                                            JmeBonePoseSampler sampler,
                                            ModuleRenderPlan.ResolvedMarker marker,
                                            Matrix4f cameraTransform,
                                            Matrix4f worldTransform) {
        if (marker == null) return null;
        Source source = marker.mainGun() ? Source.ROOT : Source.MODULE;
        int boneIndex = marker.boneIndex();
        if (source == Source.ROOT && boneIndex < 0) {
            boneIndex = rootBoneIndex(context == null ? null : context.modularModel(), marker.boneName());
        }
        // The published record defensively copies all four matrices, including null transform fallbacks.
        Matrix4f modelMatrix = marker.matrix();
        Matrix4f localMatrix = localMarkerMatrix(context, sampler, marker, source);
        Matrix4f cameraSpaceMatrix = cameraTransform == null
                ? null
                : new Matrix4f(cameraTransform).mul(modelMatrix);
        Matrix4f worldSpaceMatrix = worldTransform == null
                ? null
                : new Matrix4f(worldTransform).mul(modelMatrix);
        return new ResolvedMarker(marker.boneName(), source, marker.unit(), marker.module(), boneIndex,
                localMatrix, modelMatrix, cameraSpaceMatrix, worldSpaceMatrix);
    }

    private static Matrix4f localMarkerMatrix(FirstPersonGunRenderContext context,
                                              JmeBonePoseSampler sampler,
                                              ModuleRenderPlan.ResolvedMarker marker,
                                              Source source) {
        if (marker == null) return null;
        if (source == Source.MODULE && context != null && context.moduleRenderPlan() != null) {
            ModuleRenderInstance instance = context.moduleRenderPlan().instance(marker.unit());
            if (instance != null && instance.modularModel() != null) {
                Matrix4f local = instance.modularModel().compiledModel().markerMatrix(marker.boneName(), false);
                if (local != null) return local;
            }
        }
        if (source == Source.ROOT) {
            Matrix4f root = rootBone(context == null ? null : context.modularModel(), sampler, marker.boneName(), false);
            if (root != null) return root;
        }
        return marker.matrix();
    }

    private static int rootBoneIndex(ModularRenderModel model, String boneName) {
        if (model == null || boneName == null || boneName.isBlank()) return -1;
        int markerIndex = model.markerIndex().indexOf(boneName);
        return markerIndex >= 0 ? markerIndex : model.boneIndex().indexOf(boneName);
    }

    public static Function<String, Matrix4f> rootResolver(JmeBonePoseSampler sampler, boolean markerSpace) {
        return boneName -> rootBone(sampler, boneName, markerSpace);
    }

    public static Function<String, Matrix4f> rootResolver(ModularRenderModel model,
                                                          JmeBonePoseSampler sampler,
                                                          boolean markerSpace) {
        return boneName -> rootBone(model, sampler, boneName, markerSpace);
    }

    public static Matrix4f rootBone(JmeBonePoseSampler sampler, String boneName, boolean markerSpace) {
        if (sampler == null || boneName == null || boneName.isBlank()) return null;
        if (sampler.nativeBacked()) return NativeMarkerResolver.resolve(sampler.nativePose(), boneName, markerSpace, false);
        if (!sampler.hasBone(boneName)) return null;
        if (markerSpace) {
            return new Matrix4f(sampler.markerGlobal(boneName));
        }
        RuntimeBoneRenderStatus status = sampler.status(boneName);
        Matrix4f global = status == null ? sampler.global(boneName) : status.global();
        return global == null ? null : new Matrix4f(global);
    }

    public static Matrix4f rootBone(ModularRenderModel model, JmeBonePoseSampler sampler,
                                    String boneName, boolean markerSpace) {
        if (sampler == null || boneName == null || boneName.isBlank()) return null;
        if (sampler.nativeBacked()) return NativeMarkerResolver.resolve(sampler.nativePose(), boneName, markerSpace, false);
        int index = rootBoneIndex(model, boneName);
        if (index >= 0) {
            if (markerSpace) {
                return new Matrix4f(sampler.markerGlobal(index));
            }
            RuntimeBoneRenderStatus status = sampler.status(index);
            Matrix4f global = status == null ? sampler.global(index) : status.global();
            return global == null ? null : new Matrix4f(global);
        }
        return model == null || model.empty() ? rootBone(sampler, boneName, markerSpace) : null;
    }

    public enum Source {
        ROOT,
        MODULE
    }

    public record ResolvedMarker(String boneName,
                                 Source source,
                                 ModuleTree.Unit unit,
                                 GunDefinition.ModuleDefinition module,
                                 int boneIndex,
                                 Matrix4f localMatrix,
                                 Matrix4f modelMatrix,
                                 Matrix4f cameraSpaceMatrix,
                                 Matrix4f worldSpaceMatrix) {
        public ResolvedMarker {
            source = source == null ? Source.ROOT : source;
            localMatrix = localMatrix == null ? new Matrix4f() : new Matrix4f(localMatrix);
            modelMatrix = modelMatrix == null ? new Matrix4f() : new Matrix4f(modelMatrix);
            cameraSpaceMatrix = cameraSpaceMatrix == null ? new Matrix4f(modelMatrix) : new Matrix4f(cameraSpaceMatrix);
            worldSpaceMatrix = worldSpaceMatrix == null ? new Matrix4f(modelMatrix) : new Matrix4f(worldSpaceMatrix);
        }

        public boolean mainGun() {
            return source == Source.ROOT;
        }
    }
}
