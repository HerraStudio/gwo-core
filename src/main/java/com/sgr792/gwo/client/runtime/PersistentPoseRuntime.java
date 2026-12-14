package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.client.render.context.PoseUpdate;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.animation.GunAnimationCache;
import com.sgr792.gwo.content.GunDefinition;
import org.joml.Matrix4f;

/** Generation-private pose owner whose structural data and output storage remain stable. */
public final class PersistentPoseRuntime {
    private final RuntimeBonePose pose;
    private long poseGeneration;

    public PersistentPoseRuntime(GltfModelCache.BakedGltfModel model, GunDefinition definition,
                                 GunAnimationCache.AnimationSet animationSet, RuntimeBaseSample base,
                                 RuntimeAnimationSnapshot snapshot) {
        pose = RuntimeBonePose.bake(model, null, definition, animationSet, base, snapshot);
        poseGeneration = pose.outputGeneration();
    }

    public long update(PoseUpdate update) {
        pose.updateInPlace(update);
        poseGeneration = pose.outputGeneration();
        return poseGeneration;
    }

    public long poseGeneration() { return poseGeneration; }
    public int compileCount() { return pose.structureCompileCount(); }
    public Matrix4f[] globalStorage() { return pose.globalStorage(); }
    public RuntimeBoneRenderStatus[] statusStorage() { return pose.statusStorage(); }
    public FlattenedBonePose flattened() { return pose.flattened(); }
    public RuntimeBonePose pose() { return pose; }
}
