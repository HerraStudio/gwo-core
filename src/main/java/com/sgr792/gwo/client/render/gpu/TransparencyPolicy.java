package com.sgr792.gwo.client.render.gpu;

/** Shared transparency and Iris glass-sidecar classification. */
public final class TransparencyPolicy {
    private static final float VISIBLE_ALPHA_EPSILON = 0.001F;

    private TransparencyPolicy() {}

    public static boolean isTransparent(GltfRenderMaterial material) {
        return material != null && material.transparent();
    }

    public static boolean isVisible(float alphaMultiplier) {
        return Float.isFinite(alphaMultiplier) && alphaMultiplier > VISIBLE_ALPHA_EPSILON;
    }

    public static boolean usesNeutralIrisPbr(boolean transparentPass, boolean opticalSurface) {
        return transparentPass && !opticalSurface;
    }

    public static boolean usesOpticalIrisPbr(boolean transparentPass, boolean opticalSurface) {
        return transparentPass && opticalSurface;
    }
}
