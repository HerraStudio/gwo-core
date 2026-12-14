package com.sgr792.gwo.client.jme;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.animation.AnimationPose;
import com.sgr792.gwo.client.animation.GunAnimationCache;
import com.sgr792.gwo.client.runtime.RuntimeBonePose;
import com.sgr792.gwo.client.runtime.RuntimeBonePoseCache;
import com.sgr792.gwo.client.runtime.RuntimeBoneRenderStatus;
import com.sgr792.gwo.client.runtime.RuntimeAnimationSnapshot;
import com.sgr792.gwo.client.runtime.RuntimeBaseSample;
import com.sgr792.gwo.client.runtime.FlattenedBonePose;
import com.sgr792.gwo.client.runtime.PersistentPoseRuntime;
import com.sgr792.gwo.client.render.context.PoseUpdate;
import com.sgr792.gwo.content.GunDefinition;
import org.joml.Matrix4f;

public final class JmeBonePoseSampler implements AutoCloseable {
    private final java.util.Map<GltfModelCache.BakedGltfModel, JmeBonePoseSampler> nativeAttachments = new java.util.IdentityHashMap<>();

    /** Attachment instances belong to the published gun frame owner, not a global mutable cache. */
    public JmeBonePoseSampler nativeAttachment(GltfModelCache.BakedGltfModel target, AnimationPose pose) {
        if (closed) throw new IllegalStateException("Pose sampler closed");
        if (target == null || !target.hasNativePose()) throw new IllegalArgumentException("Native attachment required");
        RuntimeBonePose attachment = runtime().nativeAttachment(target, pose);
        var child = nativeAttachments.get(target);
        if (child == null || child.runtimePose != attachment) {
            if (child != null) child.close();
            child = new JmeBonePoseSampler(target, attachment);
            child.ownsPose = false; // The receiver pose owns this child, not the borrowed wrapper.
            nativeAttachments.put(target, child);
        }
        return child;
    }
    private FrozenAttachments frozenAttachments;

    private static final class FrozenAttachments {
        final java.util.LinkedHashMap<AnimationPose, JmeBonePoseSampler> javaPoses =
                new java.util.LinkedHashMap<>(16, .75f, true);
        final java.util.IdentityHashMap<GltfModelCache.BakedGltfModel, AnimationPose> nativeViews =
                new java.util.IdentityHashMap<>();
    }

    /** Only an immutable display receiver can reuse its retargeted attachments across frames. */
    public static JmeBonePoseSampler createFrozen(GltfModelCache.BakedGltfModel model, AnimationPose pose) {
        var sampler = createIsolated(model, pose);
        sampler.frozenAttachments = new FrozenAttachments();
        return sampler;
    }

    public boolean frozen() { return frozenAttachments != null; }

    public JmeBonePoseSampler frozenAttachment(GltfModelCache.BakedGltfModel target, AnimationPose view) {
        if (!frozen() || closed) throw new IllegalStateException("Expected a live frozen receiver");
        if (target.hasNativePose()) {
            if (frozenAttachments.nativeViews.get(target) == view) return nativeAttachments.get(target);
            var child = nativeAttachment(target, view);
            frozenAttachments.nativeViews.put(target, view);
            return child;
        }
        var cache = frozenAttachments.javaPoses;
        var child = cache.get(view);
        if (child == null) {
            if (cache.size() >= 64) cache.pollFirstEntry().getValue().close();
            child = createLazy(target, view);
            cache.put(view, child);
        }
        return child;
    }

    private boolean ownsPose;
    private boolean closed;
    private static final float MARKER_BONE_X_CORRECTION = (float) Math.toRadians(90.0F);
    private final GltfModelCache.BakedGltfModel model;
    private RuntimeBonePose runtimePose;
    private AnimationPose lazyPose;
    private PersistentPoseRuntime persistentRuntime;

    private JmeBonePoseSampler(GltfModelCache.BakedGltfModel model, AnimationPose pose) {
        this.model = model;
        this.runtimePose = RuntimeBonePoseCache.get(model, pose);
    }

    private JmeBonePoseSampler(GltfModelCache.BakedGltfModel model, RuntimeBonePose runtimePose) {
        this.ownsPose=true;
        this.model = model;
        this.runtimePose = runtimePose;
    }

    private JmeBonePoseSampler(GltfModelCache.BakedGltfModel model, PersistentPoseRuntime runtime) {
        this.ownsPose=true;
        this.model = model;
        this.persistentRuntime = runtime;
        this.runtimePose = runtime.pose();
    }

    private JmeBonePoseSampler(GltfModelCache.BakedGltfModel model, AnimationPose pose,
                               GunDefinition definition, GunAnimationCache.AnimationSet animationSet) {
        this.model = model;
        this.runtimePose = RuntimeBonePoseCache.get(model, pose, definition, animationSet);
    }

    private JmeBonePoseSampler(GltfModelCache.BakedGltfModel model,
                               GunDefinition definition, GunAnimationCache.AnimationSet animationSet) {
        this(model, definition, animationSet, null);
    }

    private JmeBonePoseSampler(GltfModelCache.BakedGltfModel model,
                               GunDefinition definition, GunAnimationCache.AnimationSet animationSet,
                               RuntimeBaseSample baseSample) {
        this(model, definition, animationSet, baseSample, null);
    }

    private JmeBonePoseSampler(GltfModelCache.BakedGltfModel model,
                               GunDefinition definition, GunAnimationCache.AnimationSet animationSet,
                               RuntimeBaseSample baseSample,
                               RuntimeAnimationSnapshot animationSnapshot) {
        this.model = model;
        this.runtimePose = RuntimeBonePoseCache.getRuntime(model, definition, animationSet, baseSample,
                animationSnapshot);
    }

    private JmeBonePoseSampler(GltfModelCache.BakedGltfModel model, AnimationPose pose, boolean lazy) {
        this.ownsPose=true;
        this.model = model;
        this.lazyPose = pose;
    }

    /** Attachments usually need named transforms, not a complete render-status bake. */
    public static JmeBonePoseSampler createLazy(GltfModelCache.BakedGltfModel model, AnimationPose pose) {
        return new JmeBonePoseSampler(model, pose, true);
    }

    private RuntimeBonePose runtime() {
        if(closed)throw new IllegalStateException("Pose sampler closed");
        if (runtimePose == null) runtimePose = RuntimeBonePose.bake(model, lazyPose);
        return runtimePose;
    }

    public static JmeBonePoseSampler create(GltfModelCache.BakedGltfModel model, AnimationPose pose) {
        return new JmeBonePoseSampler(model, pose);
    }

    public static JmeBonePoseSampler create(GltfModelCache.BakedGltfModel model, AnimationPose pose,
                                            GunDefinition definition, GunAnimationCache.AnimationSet animationSet) {
        return new JmeBonePoseSampler(model, pose, definition, animationSet);
    }

    public static JmeBonePoseSampler createRuntime(GltfModelCache.BakedGltfModel model,
                                                   GunDefinition definition,
                                                   GunAnimationCache.AnimationSet animationSet) {
        return new JmeBonePoseSampler(model, definition, animationSet);
    }

    /** Creates a generation-private sampler that cannot alias the mutable runtime-pose cache. */
    public static JmeBonePoseSampler createIsolated(GltfModelCache.BakedGltfModel model, AnimationPose pose) {
        return new JmeBonePoseSampler(model, RuntimeBonePose.bake(model, pose));
    }

    public static JmeBonePoseSampler createPersistentRuntime(GltfModelCache.BakedGltfModel model,
                                                              GunDefinition definition,
                                                              GunAnimationCache.AnimationSet animationSet,
                                                              RuntimeBaseSample baseSample,
                                                              RuntimeAnimationSnapshot snapshot) {
        return new JmeBonePoseSampler(model,
                new PersistentPoseRuntime(model, definition, animationSet, baseSample, snapshot));
    }

    public static JmeBonePoseSampler createRuntime(GltfModelCache.BakedGltfModel model,
                                                   GunDefinition definition,
                                                   GunAnimationCache.AnimationSet animationSet,
                                                   RuntimeBaseSample baseSample) {
        return new JmeBonePoseSampler(model, definition, animationSet, baseSample);
    }

    public static JmeBonePoseSampler createRuntime(GltfModelCache.BakedGltfModel model,
                                                   GunDefinition definition,
                                                   GunAnimationCache.AnimationSet animationSet,
                                                   RuntimeBaseSample baseSample,
                                                   RuntimeAnimationSnapshot animationSnapshot) {
        return new JmeBonePoseSampler(model, definition, animationSet, baseSample, animationSnapshot);
    }

    public boolean runtimeBacked() {
        return model != null && model.jmeRuntime() != null;
    }

    public boolean hasBone(String boneName) {
        if (lazyPose != null && model.nodeInfo(boneName) != null) return true;
        return runtime().hasBone(boneName);
    }

    public void placeBindSubtree(String root, Matrix4f transform) {
        runtime().placeBindSubtree(root, transform);
    }

    public Matrix4f global(String boneName) {
        if (lazyPose != null && model.nodeInfo(boneName) != null) return lazyPose.global(boneName);
        return runtime().global(boneName);
    }

    public Matrix4f global(int boneIndex) {
        return runtime().global(boneIndex);
    }

    public Matrix4f markerGlobal(String boneName) {
        if (nativeBacked()) return com.sgr792.gwo.client.render.context.NativeMarkerResolver.resolve(
                nativePose(), boneName, true, false);
        return correctMarkerMatrix(global(boneName));
    }

    public Matrix4f markerGlobal(int boneIndex) {
        return correctMarkerMatrix(runtime().global(boneIndex));
    }

    public Matrix4f global(String boneName, AnimationPose.BoneVisibility visibility) {
        if (lazyPose != null && model.nodeInfo(boneName) != null) {
            if (visibility == null || visibility == AnimationPose.BoneVisibility.NONE
                    || !visibility.hidden(boneName) || !lazyPose.animated()) return global(boneName);
            return new Matrix4f(lazyPose.global(boneName, visibility));
        }
        return runtime().global(boneName, visibility);
    }

    public Matrix4f markerGlobal(String boneName, AnimationPose.BoneVisibility visibility) {
        return correctMarkerMatrix(global(boneName, visibility));
    }

    public Matrix4f bindGlobal(String boneName) {
        if (lazyPose != null && model.nodeInfo(boneName) != null) return lazyPose.bindGlobal(boneName);
        return runtime().bindGlobal(boneName);
    }

    public Matrix4f bindGlobal(int boneIndex) {
        return runtime().bindGlobal(boneIndex);
    }

    public Matrix4f markerBindGlobal(String boneName) {
        return correctMarkerMatrix(bindGlobal(boneName));
    }

    public RuntimeBoneRenderStatus status(String boneName) {
        return runtime().status(boneName);
    }

    public RuntimeBoneRenderStatus status(int boneIndex) {
        return runtime().status(boneIndex);
    }

    public int boneIndex(String boneName) {
        return runtime().boneIndex(boneName);
    }

    public FlattenedBonePose flattened() {
        return runtime().flattened();
    }

    /** Updates a generation-private runtime pose without replacing its preallocated bone backing. */
    public void updateIsolated(AnimationPose pose, GunDefinition definition,
                               GunAnimationCache.AnimationSet animationSet,
                               RuntimeBaseSample baseSample, RuntimeAnimationSnapshot snapshot) {
        runtime().update(pose, definition, animationSet, baseSample, snapshot);
        lazyPose = null;
    }

    /** Updates an isolated legacy/simple pose without accidentally enabling the local runtime graph. */
    public void updateIsolated(AnimationPose pose) {
        if (closed) throw new IllegalStateException("Pose sampler closed");
        if (lazyPose != null) {
            if (runtimePose != null) runtimePose.close();
            lazyPose = pose;
            runtimePose = null;
        } else runtime().update(pose, null, null, null, null);
    }

    public long updatePersistent(PoseUpdate update) {
        if (persistentRuntime == null) throw new IllegalStateException("Sampler is not persistent-runtime backed");
        return persistentRuntime.update(update);
    }

    public long poseGeneration() { return persistentRuntime == null ? 0L : persistentRuntime.poseGeneration(); }

    public boolean persistentRuntimeBacked() { return persistentRuntime != null; }
    public boolean nativeBacked(){if(closed)throw new IllegalStateException("Pose sampler closed");return model!=null&&model.hasNativePose();}
    public com.sgr792.gwo.media.RuntimePose nativePose(){return runtime().nativePose();}
    @Override public void close(){
        if(closed)return;
        RuntimeException failure=null;
        for(var child:nativeAttachments.values())try{child.close();}catch(RuntimeException caught){
            if(failure==null)failure=caught;else failure.addSuppressed(caught);
        }
        if(ownsPose&&runtimePose!=null)try{runtimePose.close();}catch(RuntimeException caught){
            if(failure==null)failure=caught;else failure.addSuppressed(caught);
        }
        if(failure!=null)throw failure;
        if (frozenAttachments != null) {
            frozenAttachments.javaPoses.values().forEach(JmeBonePoseSampler::close);
            frozenAttachments.javaPoses.clear();
            frozenAttachments.nativeViews.clear();
        }
        nativeAttachments.clear();closed=true;
    }

    public static Matrix4f correctMarkerMatrix(Matrix4f matrix) {
        return matrix == null ? null : new Matrix4f(matrix).rotateX(MARKER_BONE_X_CORRECTION);
    }
}
