package com.sgr792.gwo.client.render.gpu;

import com.sgr792.gwo.client.render.GwoRenderPass;

/** Shared material and shader-pack routing decisions for every GPU submission path. */
public final class PbrBindingPolicy {
    private PbrBindingPolicy() {}

    public static GltfRenderMaterial route(GltfRenderMaterial material, boolean shaderPackInUse) {
        return material == null ? null : material.forShaderPack(shaderPackInUse);
    }

    public static GltfRenderMaterial route(GltfRenderMaterial authored, GltfRenderMaterial vanilla,
                                           boolean shaderPackInUse) {
        return shaderPackInUse ? authored : vanilla;
    }

    public static boolean usesShaderPackMaterial(GwoRenderPass pass, boolean shaderPackInUse) {
        return shaderPackInUse && pass != null && pass.shaderPackShaderAllowed();
    }

    public static boolean usesExtendedTargets(GwoRenderPass pass, boolean shaderPackInUse,
                                              boolean shadowPass) {
        return shaderPackInUse && !shadowPass && pass != null && pass.irisExtendedTargetsAllowed();
    }

    public static boolean usesTransparentBlend(GltfRenderMaterial material, GwoRenderPass pass,
                                               boolean shaderPackInUse, boolean shadowPass) {
        return usesShaderPackMaterial(pass, shaderPackInUse) && !shadowPass
                && TransparencyPolicy.isTransparent(material);
    }
}
