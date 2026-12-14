package com.sgr792.gwo.client.hud;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.sgr792.gwo.GwoMod;
import java.io.IOException;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Stores each stable HUD layer over black and white, in a pair of panel-sized GPU targets. */
@EventBusSubscriber(modid = GwoMod.MOD_ID, value = Dist.CLIENT)
public final class CachedHudPanel {
    public static final CachedHudPanel WEAPON = new CachedHudPanel(true);
    public static final CachedHudPanel ARMOR = new CachedHudPanel(false);
    private static ShaderInstance shader;
    private static TextureTarget captureStrip;
    private static final float[] BLACK = {0, 0, 0, 1};
    private static final float[] WHITE = {1, 1, 1, 1};

    private Object state;
    private Language language;
    private boolean forceUnicode, japaneseGlyphs;
    private int width, height;
    private double guiScale;
    private float projectionX, projectionY;
    private final CaptureDelay captureDelay;
    private boolean ready;
    private Pixels pixels;
    private TextureTarget black, white;
    private VertexBuffer panelQuad;
    private Pixels uploadedPixels;
    private int uploadedWidth, uploadedHeight;

    private CachedHudPanel(boolean fastCapture) {
        captureDelay = new CaptureDelay(fastCapture);
    }

    static final class CaptureDelay {
        private static final long STABLE_NANOS = 160_000_000L;
        private static final long FAST_WINDOW_NANOS = 32_000_000L;
        private static final int FAST_DIRECT_DRAWS = 10;
        private final boolean fastCapture;
        private long stableSince;
        private long failedAt;
        private boolean waitingToRetry;
        private int directDraws;

        CaptureDelay(boolean fastCapture) {
            this.fastCapture = fastCapture;
        }

        void stateChanged(long now) {
            stableSince = now;
            directDraws = 0;
        }

        boolean dueAfterDirectDraw(long now) {
            if (waitingToRetry) {
                if (now - failedAt < STABLE_NANOS) return false;
                waitingToRetry = false;
            }
            long stableNanos = now - stableSince;
            if (stableNanos >= STABLE_NANOS) return true;
            // At high frame rates a single ammo value already spans many identical HUD draws.
            return fastCapture && stableNanos <= FAST_WINDOW_NANOS && ++directDraws >= FAST_DIRECT_DRAWS;
        }

        void captureFailed(long now) {
            failedAt = now;
            waitingToRetry = true;
        }
    }

    @SubscribeEvent
    public static void registerShader(RegisterShadersEvent event) throws IOException {
        shader = null;
        var id = ResourceLocation.fromNamespaceAndPath(GwoMod.MOD_ID, "hud_panel");
        if (event.getResourceProvider().getResource(id.withPath("shaders/core/hud_panel.json")).isPresent()) {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), id, DefaultVertexFormat.POSITION_TEX),
                    loaded -> shader = loaded);
        }
    }

    public record Bounds(float left, float top, float right, float bottom) {}

    record Pixels(int left, int bottom, int width, int height) {
        static Pixels from(Bounds b, int width, int height, float scaleX, float scaleY) {
            int x0 = Math.clamp((int) Math.floor(b.left * scaleX) - 2, 0, width);
            int x1 = Math.clamp((int) Math.ceil(b.right * scaleX) + 2, x0, width);
            int y0 = Math.clamp((int) Math.floor(b.top * scaleY) - 2, 0, height);
            int y1 = Math.clamp((int) Math.ceil(b.bottom * scaleY) + 2, y0, height);
            return new Pixels(x0, height - y1, x1 - x0, y1 - y0);
        }
    }

    /** On a miss the caller draws its ordinary layer into the current target on this frame. */
    public boolean drawIfStable(GuiGraphics graphics, Object current, Supplier<Bounds> bounds, Runnable draw) {
        var mc = Minecraft.getInstance();
        var projection = RenderSystem.getProjectionMatrix();
        if (shader == null || mc.screen != null || !plainXY(graphics.pose().last().pose())
                || !plainXY(RenderSystem.getModelViewMatrix()) || projection.m30() != -1 || projection.m31() != 1
                || projection.m00() <= 0 || projection.m11() >= 0) return false;
        var window = mc.getWindow();
        boolean unicode = mc.options.forceUnicodeFont().get();
        boolean japanese = mc.options.japaneseGlyphVariants().get();
        if (!current.equals(state) || language != Language.getInstance() || forceUnicode != unicode
                || japaneseGlyphs != japanese || width != window.getWidth()
                || height != window.getHeight() || guiScale != window.getGuiScale()
                || projectionX != projection.m00() || projectionY != projection.m11()) {
            state = current;
            language = Language.getInstance();
            forceUnicode = unicode;
            japaneseGlyphs = japanese;
            width = window.getWidth();
            height = window.getHeight();
            guiScale = window.getGuiScale();
            projectionX = projection.m00();
            projectionY = projection.m11();
            captureDelay.stateChanged(System.nanoTime());
            ready = false;
            return false;
        }
        if (!ready) {
            if (!captureDelay.dueAfterDirectDraw(System.nanoTime())) return false;
            pixels = Pixels.from(bounds.get(), width, height, width * projectionX / 2, -height * projectionY / 2);
            if (pixels.width <= 0 || pixels.height <= 0 || !capture(graphics, draw)) {
                captureDelay.captureFailed(System.nanoTime());
                return false;
            }
            ready = true;
        }
        paint(graphics);
        return true;
    }

    private static boolean plainXY(Matrix4fc matrix) {
        return (matrix.properties() & Matrix4fc.PROPERTY_TRANSLATION) != 0 && matrix.m30() == 0 && matrix.m31() == 0;
    }

    private boolean capture(GuiGraphics graphics, Runnable draw) {
        if (GL11.glIsEnabled(GL11.GL_SCISSOR_TEST) || GL11.glIsEnabled(GL30.GL_FRAMEBUFFER_SRGB)
                || GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_SAMPLE_BUFFERS) != 0) return false;
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int target = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        if (viewport[0] != 0 || viewport[1] != 0 || viewport[2] != width || viewport[3] != height) return false;
        graphics.flush();
        try {
            int stripHeight = Math.max(1, pixels.bottom + pixels.height);
            if (captureStrip == null) {
                captureStrip = new TextureTarget(width, stripHeight, true, Minecraft.ON_OSX);
            } else if (captureStrip.width != width || captureStrip.height < stripHeight || captureStrip.height > height) {
                captureStrip.resize(width, stripHeight, Minecraft.ON_OSX);
            }
            black = fit(black);
            white = fit(white);
            renderInto(black, BLACK, graphics, draw);
            renderInto(white, WHITE, graphics, draw);
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target);
            RenderSystem.viewport(0, 0, width, height);
        }
        return true;
    }

    private TextureTarget fit(TextureTarget target) {
        if (target == null) return new TextureTarget(pixels.width, pixels.height, false, Minecraft.ON_OSX);
        if (target.width != pixels.width || target.height != pixels.height) {
            target.resize(pixels.width, pixels.height, Minecraft.ON_OSX);
        }
        return target;
    }

    private void renderInto(TextureTarget target, float[] background, GuiGraphics graphics, Runnable draw) {
        captureStrip.bindWrite(false);
        // Rasterize at the original window coordinates. Moving the viewport origin can change
        // nearest-filtered font and icon samples at a texel boundary. Only bottom rows need storage.
        RenderSystem.viewport(0, 0, width, height);
        RenderSystem.enableScissor(pixels.left, pixels.bottom, pixels.width, pixels.height);
        try {
            GL30.glClearBufferfv(GL11.GL_COLOR, 0, background);
            GL30.glClearBufferfv(GL11.GL_DEPTH, 0, WHITE);
        } finally {
            RenderSystem.disableScissor();
        }
        draw.run();
        graphics.flush();
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, captureStrip.frameBufferId);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target.frameBufferId);
        GL30.glBlitFramebuffer(pixels.left, pixels.bottom, pixels.left + pixels.width, pixels.bottom + pixels.height,
                0, 0, pixels.width, pixels.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
    }

    private void paint(GuiGraphics graphics) {
        graphics.flush();
        // GuiGraphics.flush() returns with depth testing enabled in 1.21.1.
        int previousSampler = RenderSystem.getShaderTexture(1);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        try {
            RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, black.getColorTextureId());
            RenderSystem.setShaderTexture(1, white.getColorTextureId());
            if (panelQuad == null) panelQuad = new VertexBuffer(VertexBuffer.Usage.STATIC);
            panelQuad.bind();
            try {
                if (uploadedWidth != width || uploadedHeight != height || !pixels.equals(uploadedPixels)) {
                    uploadPanelQuad();
                }
                drawPanelQuad();
            } finally {
                VertexBuffer.unbind();
            }
        } finally {
            RenderSystem.setShaderTexture(1, previousSampler);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
        }
    }

    private void drawPanelQuad() {
        ShaderInstance active = RenderSystem.getShader();
        if (active != shader || active.MODEL_VIEW_MATRIX != null || active.PROJECTION_MATRIX != null
                || active.COLOR_MODULATOR != null) {
            panelQuad.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), active);
            return;
        }
        // hud_panel uses clip-space positions and exactly two samplers. Avoid constructing
        // every default sampler name for each cached panel on every frame.
        active.setSampler("Sampler0", RenderSystem.getShaderTexture(0));
        active.setSampler("Sampler1", RenderSystem.getShaderTexture(1));
        active.apply();
        try {
            panelQuad.draw();
        } finally {
            active.clear();
        }
    }

    /** Only screen geometry changes the quad. A new ammo count can reuse it after recapture. */
    private void uploadPanelQuad() {
        float l = 2f * pixels.left / width - 1;
        float r = 2f * (pixels.left + pixels.width) / width - 1;
        float b = 2f * pixels.bottom / height - 1;
        float t = 2f * (pixels.bottom + pixels.height) / height - 1;
        var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.addVertex(l, t, 0).setUv(0, 1);
        quad.addVertex(l, b, 0).setUv(0, 0);
        quad.addVertex(r, b, 0).setUv(1, 0);
        quad.addVertex(r, t, 0).setUv(1, 1);
        panelQuad.upload(quad.buildOrThrow());
        uploadedPixels = pixels;
        uploadedWidth = width;
        uploadedHeight = height;
    }

    public void invalidate() {
        state = null;
        ready = false;
    }

    static void clearAll() {
        WEAPON.release();
        ARMOR.release();
        if (captureStrip != null) captureStrip.destroyBuffers();
        captureStrip = null;
    }

    private void release() {
        invalidate();
        if (panelQuad != null) panelQuad.close();
        panelQuad = null;
        uploadedPixels = null;
        if (black != null) black.destroyBuffers();
        if (white != null) white.destroyBuffers();
        black = null;
        white = null;
    }
}
