package com.sgr792.gwo.client.render.scope;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** One cached instrument texture; upload only when the shared reading changes. */
final class RangefinderReticleTexture {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gwo", "dynamic/rangefinder_reading");
    private static final String CHARACTERS = "0123456789-LmOCKHIDVE";
    private static final String[] GLYPHS = {
        "01110/10001/10011/10101/11001/10001/01110",
        "00100/01100/00100/00100/00100/00100/01110",
        "01110/10001/00001/00010/00100/01000/11111",
        "11110/00001/00001/01110/00001/00001/11110",
        "00010/00110/01010/10010/11111/00010/00010",
        "11111/10000/10000/11110/00001/00001/11110",
        "01110/10000/10000/11110/10001/10001/01110",
        "11111/00001/00010/00100/01000/01000/01000",
        "01110/10001/10001/01110/10001/10001/01110",
        "01110/10001/10001/01111/00001/00001/01110",
        "00000/00000/00000/11111/00000/00000/00000",
        "10000/10000/10000/10000/10000/10000/11111",
        "00000/00000/11010/10101/10101/10101/10101",
        "01110/10001/10001/10001/10001/10001/01110",
        "01111/10000/10000/10000/10000/10000/01111",
        "10001/10010/10100/11000/10100/10010/10001",
        "10001/10001/10001/11111/10001/10001/10001",
        "11111/00100/00100/00100/00100/00100/11111",
        "11110/10001/10001/10001/10001/10001/11110",
        "10001/10001/10001/10001/10001/01010/00100",
        "11111/10000/10000/11110/10000/10000/11111"
    };
    private static DynamicTexture texture;
    private static String previous;
    private RangefinderReticleTexture() {}

    static ResourceLocation update(String text) {
        if (texture == null) {
            texture = new DynamicTexture(new NativeImage(256, 256, true));
            Minecraft.getInstance().getTextureManager().register(ID, texture);
        }
        if (!text.equals(previous)) {
            NativeImage pixels = texture.getPixels();
            if (pixels == null) return ID;
            pixels.fillRect(0, 0, 256, 256, 0);
            int argb = RangefinderDisplay.color(text);
            int abgr = (argb & 0xFF00FF00) | ((argb >>> 16) & 255) | ((argb & 255) << 16);
            draw(pixels, RangefinderDisplay.status(text), 68, 94, 2, abgr);
            String digits = RangefinderDisplay.digits(text);
            draw(pixels, digits, 68 + (4 - digits.length()) * 24, 118, 4, abgr);
            draw(pixels, "m", 172, 132, 2, abgr);
            // Lens UVs extend beyond this small overlay. Clamp to its transparent border,
            // otherwise a DynamicTexture's default REPEAT tiles the digits across the lens.
            texture.bind();
            pixels.upload(0, 0, 0, 0, 0, 256, 256, false, true, false, false);
            previous = text;
        }
        return ID;
    }

    static void clear() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(ID);
        texture = null;
        previous = null;
    }

    private static void draw(NativeImage pixels, String text, int left, int top, int size, int color) {
        for (int i = 0; i < text.length(); i++) {
            int glyph = CHARACTERS.indexOf(text.charAt(i));
            if (glyph < 0) continue;
            String[] rows = GLYPHS[glyph].split("/");
            for (int y = 0; y < 7; y++) for (int x = 0; x < 5; x++) {
                if (rows[y].charAt(x) == '1')
                    pixels.fillRect(left + i * 6 * size + x * size, top + y * size, size, size, color);
            }
        }
    }
}
