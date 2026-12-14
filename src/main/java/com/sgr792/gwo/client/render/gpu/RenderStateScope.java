package com.sgr792.gwo.client.render.gpu;

import com.mojang.blaze3d.systems.RenderSystem;

/** Applies and restores the shared raster state contract without allocating per draw. */
public final class RenderStateScope {
    public enum ApplyMode {
        /** Preserve states that the enclosing RenderType already configured unless material forbids them. */
        RESTRICT_ONLY,
        /** Fully establish every state for a direct-render pipeline key. */
        FULL
    }

    private RenderStateScope() {}

    public static void apply(ApplyMode mode, boolean transparent, boolean depthWrite,
                             boolean depthTest, boolean doubleSided) {
        if (transparent) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        } else if (mode == ApplyMode.FULL) {
            RenderSystem.disableBlend();
        }

        if (mode == ApplyMode.FULL || !depthWrite) RenderSystem.depthMask(depthWrite);
        if (mode == ApplyMode.FULL || !depthTest) {
            if (depthTest) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
        }
        if (mode == ApplyMode.FULL || doubleSided) {
            if (doubleSided) RenderSystem.disableCull(); else RenderSystem.enableCull();
        }
    }

    public static void restore(float red, float green, float blue, float alpha,
                               boolean depthWrite, boolean depthTest,
                               boolean cull, boolean blend) {
        RenderSystem.setShaderColor(red, green, blue, alpha);
        RenderSystem.depthMask(depthWrite);
        if (depthTest) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
        if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
        if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
    }
}
