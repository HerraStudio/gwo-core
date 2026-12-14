package com.sgr792.gwo.client.render.entity;

import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import java.io.IOException;

/** Black emission texels must be discarded even when a shader pack overrides blending. */
final class TrainingTargetEmissionTexture extends SimpleTexture {
    TrainingTargetEmissionTexture(ResourceLocation location) {
        super(location);
    }

    @Override
    protected TextureImage getTextureImage(ResourceManager resources) {
        TextureImage image = super.getTextureImage(resources);
        try {
            var pixels = image.getImage();
            for (int y = 0; y < pixels.getHeight(); y++) {
                for (int x = 0; x < pixels.getWidth(); x++) {
                    int color = pixels.getPixelRGBA(x, y);
                    if ((color & 0x00FFFFFF) == 0) pixels.setPixelRGBA(x, y, 0);
                }
            }
        } catch (IOException ignored) {
            // Preserve SimpleTexture's normal missing-resource handling.
        }
        return image;
    }
}
