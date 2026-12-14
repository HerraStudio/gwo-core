package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.mixin.FontAccessor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Uses the original Minecraft font sets while preventing the refit canvas' fractional scale from
 * minifying individual glyph pixels. Geometry still follows the adaptive canvas; only glyph size
 * is quantized to an integer pixel multiple and its origin is snapped to the physical pixel grid.
 */
final class RefitPixelFont extends Font {
    private float canvasScale = 1.0F;
    private float glyphScale = 1.0F;
    private float guiScale = 1.0F;
    private boolean canvasActive;

    private RefitPixelFont(FontAccessor source) {
        super(source::gwo$getFontSet, false);
    }

    static Font wrap(Font source) {
        if (source instanceof RefitPixelFont) return source;
        return source instanceof FontAccessor accessor ? new RefitPixelFont(accessor) : source;
    }

    static void beginCanvas(Font font, float canvasScale, double guiScale) {
        if (!(font instanceof RefitPixelFont pixelFont)) return;
        pixelFont.canvasScale = Math.max(0.001F, canvasScale);
        pixelFont.guiScale = Math.max(1.0F, (float) guiScale);
        pixelFont.glyphScale = framebufferGlyphScale(pixelFont.canvasScale * pixelFont.guiScale) / pixelFont.guiScale;
        pixelFont.canvasActive = true;
    }

    static void endCanvas(Font font) {
        if (font instanceof RefitPixelFont pixelFont) pixelFont.canvasActive = false;
    }

    static float integerGlyphScale(float canvasScale) {
        return Math.max(1.0F, Math.round(Math.max(0.001F, canvasScale)));
    }

    static int logicalWidth(int vanillaWidth, float canvasScale) {
        float safeScale = Math.max(0.001F, canvasScale);
        return (int) Math.ceil(vanillaWidth * integerGlyphScale(safeScale) / safeScale);
    }

    private static float framebufferGlyphScale(float scale) {
        // The Unicode font contains 16px glyphs displayed at 8 logical pixels.
        // Use two framebuffer pixels per logical pixel to keep Chinese strokes intact.
        return integerGlyphScale(scale * 0.5F) * 2.0F;
    }

    static int logicalWidth(int vanillaWidth, float canvasScale, float guiScale) {
        float safeScale = Math.max(0.001F, canvasScale);
        float physicalScale = safeScale * Math.max(1.0F, guiScale);
        return (int) Math.ceil(vanillaWidth * framebufferGlyphScale(physicalScale) / physicalScale);
    }

    @Override
    public int width(String text) {
        int width = super.width(text);
        return canvasActive ? logicalWidth(width, canvasScale, guiScale) : width;
    }

    @Override
    public int width(FormattedText text) {
        int width = super.width(text);
        return canvasActive ? logicalWidth(width, canvasScale, guiScale) : width;
    }

    @Override
    public int width(FormattedCharSequence text) {
        int width = super.width(text);
        return canvasActive ? logicalWidth(width, canvasScale, guiScale) : width;
    }

    @Override
    public String plainSubstrByWidth(String text, int maxWidth) {
        return super.plainSubstrByWidth(text, physicalWidth(maxWidth));
    }

    @Override
    public String plainSubstrByWidth(String text, int maxWidth, boolean fromEnd) {
        return super.plainSubstrByWidth(text, physicalWidth(maxWidth), fromEnd);
    }

    @Override
    public int drawInBatch(String text, float x, float y, int color, boolean shadow,
                           Matrix4f matrix, MultiBufferSource buffers, DisplayMode mode,
                           int backgroundColor, int packedLight) {
        return super.drawInBatch(text, x, y, color, shadow, pixelMatrix(matrix, x, y),
                buffers, mode, backgroundColor, packedLight);
    }

    @Override
    public int drawInBatch(String text, float x, float y, int color, boolean shadow,
                           Matrix4f matrix, MultiBufferSource buffers, DisplayMode mode,
                           int backgroundColor, int packedLight, boolean inverseDepth) {
        return super.drawInBatch(text, x, y, color, shadow, pixelMatrix(matrix, x, y),
                buffers, mode, backgroundColor, packedLight, inverseDepth);
    }

    @Override
    public int drawInBatch(Component text, float x, float y, int color, boolean shadow,
                           Matrix4f matrix, MultiBufferSource buffers, DisplayMode mode,
                           int backgroundColor, int packedLight) {
        return super.drawInBatch(text, x, y, color, shadow, pixelMatrix(matrix, x, y),
                buffers, mode, backgroundColor, packedLight);
    }

    @Override
    public int drawInBatch(FormattedCharSequence text, float x, float y, int color, boolean shadow,
                           Matrix4f matrix, MultiBufferSource buffers, DisplayMode mode,
                           int backgroundColor, int packedLight) {
        return super.drawInBatch(text, x, y, color, shadow, pixelMatrix(matrix, x, y),
                buffers, mode, backgroundColor, packedLight);
    }

    private int physicalWidth(int logicalWidth) {
        if (!canvasActive) return logicalWidth;
        return Math.max(0, (int) Math.floor(logicalWidth * canvasScale / glyphScale));
    }

    private Matrix4f pixelMatrix(Matrix4f matrix, float x, float y) {
        if (!canvasActive) return matrix;
        Vector3f originalOrigin = matrix.transformPosition(x, y, 0.0F, new Vector3f());
        float currentMatrixScale = (float) Math.sqrt(matrix.m00() * matrix.m00()
                + matrix.m01() * matrix.m01() + matrix.m02() * matrix.m02());
        // The GUI projection applies its scale after this matrix. Quantize in framebuffer
        // pixels so changing Minecraft's GUI scale cannot enlarge text inside fixed cards.
        float physicalScale = Math.max(0.001F, currentMatrixScale * guiScale);
        float correction = framebufferGlyphScale(physicalScale) / physicalScale;
        Matrix4f crisp = new Matrix4f(matrix);
        crisp.m00(crisp.m00() * correction);
        crisp.m01(crisp.m01() * correction);
        crisp.m02(crisp.m02() * correction);
        crisp.m10(crisp.m10() * correction);
        crisp.m11(crisp.m11() * correction);
        crisp.m12(crisp.m12() * correction);
        Vector3f correctedOrigin = crisp.transformPosition(x, y, 0.0F, new Vector3f());
        crisp.m30(crisp.m30() + Math.round(originalOrigin.x * guiScale) / guiScale - correctedOrigin.x);
        crisp.m31(crisp.m31() + Math.round(originalOrigin.y * guiScale) / guiScale - correctedOrigin.y);
        return crisp;
    }
}
