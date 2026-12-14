package com.sgr792.gwo.client.animation;

import java.util.Map;
import java.util.TreeMap;

/** Both loaders must distinguish absent channels from authored identity transforms. */
public final class BoneAnimationBuilder {
    private static final GunAnimationCache.Track POSITION_FALLBACK = track(new float[] {0, 0, 0});
    private static final GunAnimationCache.Track ROTATION_FALLBACK = track(new float[] {0, 0, 0, 1});
    private static final GunAnimationCache.Track SCALE_FALLBACK = track(new float[] {1, 1, 1});
    private GunAnimationCache.Track position;
    private GunAnimationCache.Track rotation;
    private GunAnimationCache.Track scale;

    public void set(String path, GunAnimationCache.Track track) {
        switch (path) {
            case "translation" -> position = track;
            case "rotation" -> rotation = track;
            case "scale" -> scale = track;
        }
    }

    public GunAnimationCache.BoneAnimation build() {
        return new GunAnimationCache.BoneAnimation(
                position == null ? POSITION_FALLBACK : position,
                rotation == null ? ROTATION_FALLBACK : rotation,
                scale == null ? SCALE_FALLBACK : scale,
                position != null, rotation != null, scale != null);
    }

    static GunAnimationCache.Track track(float[] value) {
        return new GunAnimationCache.Track(new TreeMap<>(Map.of(0.0F, value)));
    }
}
