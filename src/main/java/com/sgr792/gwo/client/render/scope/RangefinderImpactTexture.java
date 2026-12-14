package com.sgr792.gwo.client.render.scope;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Small hollow amber cue with a dark edge, never a filled target marker. */
final class RangefinderImpactTexture {
    private static final ResourceLocation ID = ResourceLocation.parse("gwo:dynamic/rangefinder_impact");
    private static DynamicTexture texture;
    private RangefinderImpactTexture() {}
    static ResourceLocation get() {
        if (texture == null) {
            NativeImage pixels = new NativeImage(32, 32, true);
            for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
                double radius = Math.hypot(x - 15.5, y - 15.5);
                if (radius >= 8 && radius <= 13) pixels.setPixelRGBA(x, y,
                        radius >= 9.5 && radius <= 11.5 ? 0xFF68D9FF : 0xDD101010);
            }
            texture = new DynamicTexture(pixels);
            Minecraft.getInstance().getTextureManager().register(ID, texture);
            texture.bind();
            pixels.upload(0, 0, 0, 0, 0, 32, 32, false, true, false, false);
        }
        return ID;
    }
    static void clear() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(ID);
        texture = null;
    }
}
