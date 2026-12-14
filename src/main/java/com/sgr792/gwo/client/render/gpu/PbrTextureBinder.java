package com.sgr792.gwo.client.render.gpu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sgr792.gwo.compat.IrisCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Performs the one supported Iris-tracked material texture binding sequence. */
public final class PbrTextureBinder {
    private PbrTextureBinder() {}

    public static int bindTrackedMaterial(GltfRenderMaterial material, ResourceLocation fallback) {
        if (material == null) return 0;
        // TextureTracker must know the base texture before setShaderTexture notifies Iris. Prime
        // every authored sidecar first so cold resources cannot be assigned the flat fallback.
        var textureManager = Minecraft.getInstance().getTextureManager();
        if (material.diffuse() != null) {
            var baseTexture = textureManager.getTexture(material.diffuse());
            IrisCompat.preparePreloadedTexturePbr(baseTexture);
        }
        if (material.normal() != null) textureManager.getTexture(material.normal());
        if (material.specular() != null) textureManager.getTexture(material.specular());

        // Iris owns auxiliary PBR units. Only notify it through the tracked diffuse binding;
        // a following raw GL bind would desynchronise the selected PBR holder.
        RenderSystem.setShaderTexture(0, material.textureOrDefault(0, fallback));
        return 1;
    }
}
