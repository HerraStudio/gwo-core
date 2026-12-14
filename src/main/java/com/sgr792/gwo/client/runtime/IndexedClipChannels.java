package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.client.animation.GunAnimationCache;

final class IndexedClipChannels {
    private final GunAnimationCache.Clip clip;
    private final GunAnimationCache.BoneAnimation[] indexedAnimations;
    private final boolean[] timeVaryingBones;

    private IndexedClipChannels(GunAnimationCache.Clip clip, GunAnimationCache.BoneAnimation[] indexedAnimations,
                                boolean[] timeVaryingBones) {
        this.clip = clip;
        this.indexedAnimations = indexedAnimations;
        this.timeVaryingBones = timeVaryingBones;
    }

    static IndexedClipChannels compile(GunAnimationCache.Clip clip, String[] indexedBoneNames) {
        String[] names = indexedBoneNames == null ? new String[0] : indexedBoneNames;
        GunAnimationCache.BoneAnimation[] animations = new GunAnimationCache.BoneAnimation[names.length];
        boolean[] varying = new boolean[names.length];
        if (clip != null) {
            for (int i = 0; i < names.length; i++) {
                String boneName = names[i];
                animations[i] = boneName == null ? null : clip.bones().get(boneName);
                varying[i] = animations[i] != null && animations[i].timeVarying();
            }
        }
        return new IndexedClipChannels(clip, animations, varying);
    }

    boolean hasBone(int boneIndex) {
        return boneIndex >= 0 && boneIndex < indexedAnimations.length && indexedAnimations[boneIndex] != null;
    }

    int boneCount() {
        return indexedAnimations.length;
    }

    boolean timeVarying(int boneIndex) {
        return boneIndex >= 0 && boneIndex < timeVaryingBones.length && timeVaryingBones[boneIndex];
    }

    float effectiveTime(float timeSeconds, boolean loopOverride) {
        return sampleTime(timeSeconds, loopOverride);
    }

    boolean sampleInto(int boneIndex, float timeSeconds, GunAnimationCache.MutableBoneTransform target,
                       boolean loopOverride) {
        if (!hasBone(boneIndex)) {
            target.identity();
            return false;
        }
        indexedAnimations[boneIndex].sampleInto(sampleTime(timeSeconds, loopOverride), target);
        return true;
    }

    private float sampleTime(float timeSeconds, boolean loopOverride) {
        if (clip == null || clip.length() <= 0.0F) return 0.0F;
        if (loopOverride) return timeSeconds % clip.length();
        return Math.min(timeSeconds, clip.length());
    }
}
