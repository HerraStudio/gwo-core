package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.client.sight.HybridSightBoneTransform;
import java.util.Map;
import org.joml.Matrix4f;

/** Final per-frame bone pose used by one modular weapon part. */
public record ModuleBonePose(GltfModelCache.BakedGltfModel model,
                             JmeBonePoseSampler sampler,
                             Matrix4f anchorCorrection,
                             String hybridBone,
                             String hybridAxis,
                             float hybridRadians,
                             Map<String, Matrix4f> physicsGlobals,
                             com.sgr792.gwo.media.RuntimePose nativePhysics) {
    public ModuleBonePose(GltfModelCache.BakedGltfModel model, JmeBonePoseSampler sampler, Matrix4f correction,
                          String hybridBone, String hybridAxis, float radians, Map<String, Matrix4f> physics) {
        this(model,sampler,correction,hybridBone,hybridAxis,radians,physics,null);
    }
    /** Native drawing cannot silently discard procedural transforms still evaluated in Java. */
    public void requireNativeDrawCompatible() {
        if (!Float.isFinite(hybridRadians) || Math.abs(hybridRadians) > 100
                || Math.abs(hybridRadians) > 1.0E-6F && !"j_hybrid_scope".equals(hybridBone))
            throw new IllegalStateException("Native hybrid pivot requires a signed capability");
        if (physicsGlobals != null && !physicsGlobals.isEmpty())
            throw new IllegalStateException("Native module physics transforms require migration");
        if (sampler != null && !sampler.nativeBacked())
            throw new IllegalStateException("Native module cannot use a Java pose sampler");
    }

    /** Borrowed pose, prepared immediately before use so shared static modules cannot retain another flip. */
    public com.sgr792.gwo.media.RuntimePose nativePose() {
        requireNativeDrawCompatible();
        var pose = sampler != null ? sampler.nativePose() : nativePhysics != null ? nativePhysics
                : com.sgr792.gwo.client.render.gpu.NativeModelDraw.get(model).restPose();
        int axis = switch (hybridAxis == null ? "+x" : hybridAxis) {
            case "+y", "-y" -> 1;
            case "+z", "-z" -> 2;
            default -> 0;
        };
        float radians = ("-x".equals(hybridAxis) || "-y".equals(hybridAxis) || "-z".equals(hybridAxis)) ? -hybridRadians : hybridRadians;
        try {
            // Physics already uses the module model space; cancel the animated anchor applied by the draw root.
            if(pose!=nativePhysics)pose.charmFrom(nativePhysics,
                    nativePhysics!=null && sampler!=null ? new Matrix4f(anchorCorrection).invert().get(new float[16]) : null);
            pose.hybridFlip(axis, radians);
        }
        catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        return pose;
    }

    public Matrix4f global(String boneName) {
        return globalInto(boneName, new Matrix4f());
    }

    /** Writes into caller-owned scratch storage; never publishes or mutates source matrices. */
    public Matrix4f globalInto(String boneName, Matrix4f destination) {
        Matrix4f physics = physicsGlobals == null ? null : physicsGlobals.get(boneName);
        if (physics != null) return destination.set(physics);
        Matrix4f base = baseGlobalInto(boneName, destination);
        if (Math.abs(hybridRadians) <= 1.0E-6F || !hybridDescendant(boneName)) return base;
        Matrix4f pivot = baseGlobalInto(hybridBone, new Matrix4f());
        if (Math.abs(pivot.determinant()) <= 1.0E-8F) return base;
        return destination.set(HybridSightBoneTransform.rotateAroundPivot(
                pivot, base, hybridAxis, hybridRadians));
    }

    public Matrix4f markerGlobal(String boneName) {
        if (model != null && model.hasNativePose()) {
            requireNativeDrawCompatible();
            Matrix4f marker = NativeMarkerResolver.resolve(nativePose(), boneName, false, false);
            return marker == null ? null : JmeBonePoseSampler.correctMarkerMatrix(new Matrix4f(anchorCorrection).mul(marker));
        }
        return JmeBonePoseSampler.correctMarkerMatrix(global(boneName));
    }

    private Matrix4f baseGlobalInto(String boneName, Matrix4f destination) {
        if (sampler != null && sampler.hasBone(boneName)) {
            return destination.set(anchorCorrection).mul(sampler.global(boneName));
        }
        GltfModelCache.NodeInfo info = model == null ? null : model.nodeInfo(boneName);
        return info == null ? destination.identity() : destination.set(info.globalTransform());
    }

    private boolean hybridDescendant(String boneName) {
        if (hybridBone == null || hybridBone.isBlank() || boneName == null || boneName.isBlank()) return false;
        return hybridBone.equals(boneName) || (model != null && model.hasAncestor(boneName, hybridBone));
    }
}
