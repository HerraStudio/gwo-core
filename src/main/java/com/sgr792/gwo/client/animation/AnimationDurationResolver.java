package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.content.GunDefinition;

public final class AnimationDurationResolver {
    private AnimationDurationResolver() {
    }

    /** Optional equip actions must resolve an actual clip, never an idle/fixed-time fallback. */
    public static float authoredDuration(String state, GunDefinition definition) {
        if (definition == null || definition.gltfModel() == null) return 0.0F;
        GltfModelCache.prepareGun(definition.gltfModel());
        var model = GltfModelCache.getGunIfReady(definition.gltfModel());
        if (model == null) return 0.0F;
        return GunAnimationSetCache.resolveIfReady(model, definition)
                .map(animations -> authoredDuration(state, definition, animations)).orElse(0.0F);
    }

    static float authoredDuration(String state, GunDefinition definition,
                                  GunAnimationCache.AnimationSet animations) {
        if (definition == null || state == null || state.isBlank() || animations == null) return 0.0F;
        var channel = definition.animationController().channel(state);
        String clipName = definition.animationClip(channel == null ? state : channel.clip());
        var clip = animations.exactClip(clipName);
        if (clip == null || !Float.isFinite(clip.length()) || clip.length() <= 0.0F) return 0.0F;
        float end = channel != null && channel.clipEndTime() >= 0.0F
                ? Math.min(clip.length(), channel.clipEndTime()) : clip.length();
        float start = channel == null ? 0.0F : Math.min(end, Math.max(0.0F, channel.clipStartTime()));
        return Math.max(0.0F, end - start) / (channel == null ? 1.0F : Math.max(0.001F, channel.speed()));
    }

    public static float duration(String stateName, GunDefinition definition, float fallback) {
        if (definition == null) {
            return fallback;
        }
        GunDefinition.AnimationChannel channel = definition.animationController().channel(stateName);
        float speed = channel == null ? 1.0F : Math.max(0.001F, channel.speed());
        float length = clipDuration(stateName, definition, fallback);
        float end = channel != null && channel.clipEndTime() >= 0
                ? Math.min(length, channel.clipEndTime()) : length;
        float start = channel == null ? 0 : Math.min(end, Math.max(0, channel.clipStartTime()));
        return Math.max(0, end - start) / speed;
    }

    /**
     * Returns authored clip time, before playback speed is applied. Pose sampling must use this
     * value; task and marker clocks use {@link #duration(String, GunDefinition, float)} instead.
     */
    public static float clipDuration(String stateName, GunDefinition definition, float fallback) {
        if (definition == null) return fallback;
        float embeddedDuration = embeddedClipDuration(stateName, definition);
        if (embeddedDuration > 0.0F) return embeddedDuration;
        GunDefinition.AnimationChannel channel = definition.animationController().channel(stateName);
        if (channel != null && channel.duration() > 0.0F) return channel.duration();
        return fallback;
    }

    private static float embeddedClipDuration(String stateName, GunDefinition definition) {
        if (definition.gltfModel() == null) {
            return 0.0F;
        }
        GunDefinition.AnimationChannel channel = definition.animationController().channel(stateName);
        String configuredClip = channel == null ? stateName : channel.clip();
        String embeddedClipName = definition.animationClip(configuredClip);
        GltfModelCache.prepareGun(definition.gltfModel());
        GunAnimationSetCache.prepareSources(definition);
        var model = GltfModelCache.getGunIfReady(definition.gltfModel());
        if (model == null) return 0.0F;
        GunAnimationCache.AnimationSet animations = GunAnimationSetCache.resolveIfReady(model, definition)
                .orElse(null);
        if (animations == null) return 0.0F;
        GunAnimationCache.Clip clip = animations.clip(embeddedClipName);
        return clip == null ? 0.0F : Math.max(0.0F, clip.length());
    }
}
