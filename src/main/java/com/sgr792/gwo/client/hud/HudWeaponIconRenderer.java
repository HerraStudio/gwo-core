package com.sgr792.gwo.client.hud;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.sgr792.gwo.client.GltfGunRenderer;
import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.render.context.GunRenderObject;
import com.sgr792.gwo.client.render.context.GunRenderObjectCache;
import com.sgr792.gwo.modular.ModuleTree;
import java.util.HashSet;
import com.sgr792.gwo.client.render.gpu.GwoShaders;
import com.sgr792.gwo.client.render.warmup.GwoRenderWarmup;
import com.sgr792.gwo.client.runtime.ClientModuleTreeCache;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL32;

/**
 * Generates a side-profile HUD silhouette only when the installed module signature changes.
 * Normal HUD frames draw the cached GPU texture and never render the weapon model again.
 */
public final class HudWeaponIconRenderer {
    static final int TARGET_WIDTH = 512;
    static final int TARGET_HEIGHT = 256;
    private static final int SOLID_ALPHA = 160;
    private static final HudWeaponIconCache<Entry> CACHE =
            new HudWeaponIconCache<>(entry -> entry.target().destroyBuffers());
    private static final Map<ClientModuleTreeCache.Snapshot, ClientModuleTreeCache.Snapshot> HUD_SNAPSHOTS =
            new LinkedHashMap<>(16, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<ClientModuleTreeCache.Snapshot,
                        ClientModuleTreeCache.Snapshot> eldest) {
                    return size() > 128;
                }
            };

    private static Pending pending;

    private HudWeaponIconRenderer() {}

    public static boolean render(GuiGraphics graphics, ItemStack stack, GunDefinition definition,
                                 GltfGunRenderer renderer, int x, int y, int width, int height) {

        if (graphics == null || stack == null || stack.isEmpty() || definition == null || renderer == null
                || !RenderSystem.isOnRenderThread() || GwoShaders.hudWeaponSilhouette() == null) {
            return false;
        }
        ClientModuleTreeCache.Snapshot snapshot = HUD_SNAPSHOTS.computeIfAbsent(
                ClientModuleTreeCache.get(stack), HudWeaponIconRenderer::withoutCharms);
        var key = new HudWeaponIconCache.Key(contentKey(stack, definition), snapshot.signature());
        if (pending != null && !key.equals(pending.key)) discardPending();
        Entry entry = CACHE.get(key);
        if (entry == null) {
            entry = CACHE.resolve(key, System.nanoTime(),
                    () -> GwoRenderWarmup.allowHudIconRender(stack)
                            && com.sgr792.gwo.client.StaticGunDisplay.previewReady(
                                GltfModelCache.getGunIfReady(definition.gltfModel()), definition, snapshot),
                    () -> generate(key, graphics, stack, definition, snapshot, renderer), () -> pending != null);
        }
        if (entry == null) return false;
        draw(graphics, entry, x, y, width, height);
        return true;

    }

    public static void clear() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(HudWeaponIconRenderer::clearOnRenderThread);
            return;
        }
        clearOnRenderThread();
    }

    static String contentKey(ItemStack stack, GunDefinition definition) {
        ResourceLocation contentId = GunData.contentId(stack);
        if (contentId != null) return contentId.toString();
        return definition.gltfModel() == null ? "" : definition.gltfModel().toString();
    }

    /** A HUD-only view: never changes the installed modules or their render parameters. */
    static ClientModuleTreeCache.Snapshot withoutCharms(ClientModuleTreeCache.Snapshot snapshot) {
        var excluded = new HashSet<String>();
        for (ModuleTree.Unit unit : snapshot.units()) {
            if (!unit.nodeId().equals(snapshot.rootNodeId())
                    && ("cosmetic".equalsIgnoreCase(unit.slotName())
                    || "cosmetic".equalsIgnoreCase(unit.type()))) {
                excluded.add(unit.nodeId());
            }
        }
        if (excluded.isEmpty()) return snapshot;
        boolean changed;
        do {
            changed = false;
            for (ModuleTree.Unit unit : snapshot.units()) {
                if (!unit.nodeId().equals(snapshot.rootNodeId()) && excluded.contains(unit.parentId())) {
                    changed |= excluded.add(unit.nodeId());
                }
            }
        } while (changed);
        return ClientModuleTreeCache.Snapshot.of(snapshot.rootNodeId(), snapshot.units().stream()
                .filter(unit -> !excluded.contains(unit.nodeId())).toList());
    }

    private static Entry generate(HudWeaponIconCache.Key key, GuiGraphics graphics, ItemStack stack,
                                  GunDefinition definition, ClientModuleTreeCache.Snapshot snapshot, GltfGunRenderer renderer) {
        var state = FramebufferViewportState.capture();
        try {
            if (pending == null) {
                var model = GltfModelCache.getGunIfReady(definition.gltfModel());
                if (model == null || model.isEmpty()) return null;
                var texture = definition.gltfTexture() == null
                        ? ResourceLocation.withDefaultNamespace("textures/misc/white.png") : definition.gltfTexture();
                var object = GunRenderObjectCache.get(definition, snapshot, model, texture, "hud_without_charms", null);
                pending = new Pending(key, object);
                pending.submit(graphics, stack, renderer);
                return null;
            }
            int status = GL32.glClientWaitSync(pending.fence, 0, 0L);
            if (status == GL32.GL_TIMEOUT_EXPIRED) return null;
            if (status == GL32.GL_WAIT_FAILED) throw new IllegalStateException("HUD pixel transfer failed");
            var bounds = pending.bounds();
            if (bounds != null && bounds.touchesEdge() && pending.attempts < 4) {
                pending.scale *= .68f;
                pending.submit(graphics, stack, renderer);
                return null;
            }
            TextureTarget composite = bounds == null ? null : bakeComposite(pending.source);
            discardPending();
            return composite == null ? null : new Entry(composite, bounds.withMargin(12));
        } catch (RuntimeException failure) {
            discardPending();
            return null;
        } finally {
            state.restore();
        }
    }

    private static void discardPending() {
        if (pending == null) return;
        var old = pending;
        pending = null;
        if (old.fence != 0) GL32.glDeleteSync(old.fence);
        GL15.glDeleteBuffers(old.pbo);
        var state = FramebufferViewportState.capture();
        try { old.source.destroyBuffers(); }
        finally { state.restore(); }
    }

    private static final class Pending {
        final HudWeaponIconCache.Key key;
        final GunRenderObject object;
        final TextureTarget source = new TextureTarget(TARGET_WIDTH, TARGET_HEIGHT, true, Minecraft.ON_OSX);
        final int pbo = GL15.glGenBuffers();
        long fence;
        float scale = 8f;
        int attempts;

        Pending(HudWeaponIconCache.Key key, GunRenderObject object) {
            this.key = key;
            this.object = object;
        }

        void submit(GuiGraphics graphics, ItemStack stack, GltfGunRenderer renderer) {
            graphics.flush();
            source.setFilterMode(GL11.GL_LINEAR);
            source.setClearColor(0, 0, 0, 0);
            renderTarget(source, stack, object, renderer, scale);
            int previous = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
            int row = GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
            int skipRows = GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS);
            int skipPixels = GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS);
            try {
                GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo);
                if (attempts++ == 0) GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER,
                        (long) TARGET_WIDTH * TARGET_HEIGHT * 4, GL15.GL_STREAM_READ);
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source.frameBufferId);
                GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
                GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
                GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
                GL11.glReadPixels(0, 0, TARGET_WIDTH, TARGET_HEIGHT, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
                fence = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
                if (fence == 0) throw new IllegalStateException("HUD fence unavailable");
            } finally {
                GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, row);
                GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, skipRows);
                GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, skipPixels);
                GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, previous);
            }
        }

        Bounds bounds() {
            GL32.glDeleteSync(fence);
            fence = 0;
            int previous = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo);
            try {
                ByteBuffer pixels = GL30.glMapBufferRange(GL21.GL_PIXEL_PACK_BUFFER, 0,
                        (long) TARGET_WIDTH * TARGET_HEIGHT * 4, GL30.GL_MAP_READ_BIT);
                if (pixels == null) return null;
                Bounds result;
                boolean valid;
                try { result = solidBounds(pixels); }
                finally { valid = GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER); }
                return valid ? result : null;
            } finally { GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, previous); }
        }
    }

    /** Runs the expensive S-RGB/G-alpha neighborhood shader once per module signature. */
    private static TextureTarget bakeComposite(TextureTarget source) {
        ShaderInstance shader = GwoShaders.hudWeaponSilhouette();
        if (source == null || shader == null) return null;
        TextureTarget composite = new TextureTarget(TARGET_WIDTH, TARGET_HEIGHT, false, Minecraft.ON_OSX);
        composite.setFilterMode(GL11.GL_LINEAR);
        composite.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.getModelViewStack().pushMatrix();
        try {
            composite.clear(Minecraft.ON_OSX);
            composite.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.getModelViewStack().identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            // Store straight S RGB and G alpha. Blending here would premultiply the baked RGB;
            // normal HUD blending is performed later when the cached texture is displayed.
            RenderSystem.disableBlend();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, source.getColorTextureId());
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            Matrix4f identity = new Matrix4f();
            BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                    DefaultVertexFormat.POSITION_TEX);
            buffer.addVertex(identity, -1.0F, -1.0F, 0.0F).setUv(0.0F, 0.0F);
            buffer.addVertex(identity, 1.0F, -1.0F, 0.0F).setUv(1.0F, 0.0F);
            buffer.addVertex(identity, 1.0F, 1.0F, 0.0F).setUv(1.0F, 1.0F);
            buffer.addVertex(identity, -1.0F, 1.0F, 0.0F).setUv(0.0F, 1.0F);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
            return composite;
        } catch (RuntimeException exception) {
            composite.destroyBuffers();
            return null;
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }

    private static void renderTarget(TextureTarget target, ItemStack stack, GunRenderObject renderObject,
                                     GltfGunRenderer renderer, float scale) {
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.getModelViewStack().pushMatrix();
        try {
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(
                    0.0F, TARGET_WIDTH, TARGET_HEIGHT, 0.0F, -1000.0F, 1000.0F),
                    VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.getModelViewStack().identity();
            RenderSystem.applyModelViewMatrix();
            PoseStack poseStack = new PoseStack();
            poseStack.translate(TARGET_WIDTH * 0.5F, TARGET_HEIGHT * 0.53F, 0.0F);
            poseStack.scale(scale, -scale, scale);
            poseStack.mulPose(new Quaternionf().rotationY((float) Math.PI));
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            renderer.renderModifyScreen(stack, renderObject, poseStack, buffers,
                    0x00F000F0, OverlayTexture.NO_OVERLAY, 1.0F);
            buffers.endBatch();
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }

    private static Bounds solidBounds(ByteBuffer pixels) {
        int minX = TARGET_WIDTH;
        int minY = TARGET_HEIGHT;
        int maxX = -1;
        int maxY = -1;
        for (int py = 0; py < TARGET_HEIGHT; py++) {
            int row = py * TARGET_WIDTH * 4;
            for (int px = 0; px < TARGET_WIDTH; px++) {
                int alpha = pixels.get(row + px * 4 + 3) & 0xFF;
                if (alpha < SOLID_ALPHA) continue;
                minX = Math.min(minX, px);
                minY = Math.min(minY, py);
                maxX = Math.max(maxX, px);
                maxY = Math.max(maxY, py);
            }
        }
        return maxX < minX || maxY < minY ? null : new Bounds(minX, minY, maxX, maxY);
    }

    private static void draw(GuiGraphics graphics, Entry entry, int x, int y, int width, int height) {
        Bounds bounds = entry.bounds();
        float sourceAspect = bounds.width() / (float) Math.max(1, bounds.height());
        float drawWidth = width;
        float drawHeight = drawWidth / sourceAspect;
        if (drawHeight > height) {
            drawHeight = height;
            drawWidth = drawHeight * sourceAspect;
        }
        float left = x + (width - drawWidth) * 0.5F;
        float top = y + (height - drawHeight) * 0.5F;
        float right = left + drawWidth;
        float bottom = top + drawHeight;
        float u0 = bounds.minX() / (float) TARGET_WIDTH;
        float u1 = (bounds.maxX() + 1.0F) / TARGET_WIDTH;
        float vBottom = bounds.minY() / (float) TARGET_HEIGHT;
        float vTop = (bounds.maxY() + 1.0F) / TARGET_HEIGHT;

        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, entry.target().getColorTextureId());
        Matrix4f matrix = graphics.pose().last().pose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        drawQuad(matrix, left, top, right, bottom, u0, u1, vBottom, vTop);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
        if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
        if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
    }

    private static void drawQuad(Matrix4f matrix, float left, float top, float right, float bottom,
                                 float u0, float u1, float vBottom, float vTop) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(matrix, left, top, 0.0F).setUv(u0, vTop);
        buffer.addVertex(matrix, left, bottom, 0.0F).setUv(u0, vBottom);
        buffer.addVertex(matrix, right, bottom, 0.0F).setUv(u1, vBottom);
        buffer.addVertex(matrix, right, top, 0.0F).setUv(u1, vTop);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void clearOnRenderThread() {
        try {
            CachedHudPanel.clearAll();
            GunHudEventHandler.clearPanelResources();
            discardPending();
            CACHE.clear();
        } finally {
            HUD_SNAPSHOTS.clear();
        }
    }

    private record Entry(TextureTarget target, Bounds bounds) {}

    private record FramebufferViewportState(int readFramebuffer, int drawFramebuffer,
                                            int x, int y, int width, int height) {
        static FramebufferViewportState capture() {
            int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            int[] viewport = new int[4];
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
            return new FramebufferViewportState(read, draw,
                    viewport[0], viewport[1], viewport[2], viewport[3]);
        }

        void restore() {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
            RenderSystem.viewport(x, y, width, height);
        }
    }

    private record Bounds(int minX, int minY, int maxX, int maxY) {
        int width() {
            return maxX - minX + 1;
        }

        int height() {
            return maxY - minY + 1;
        }

        boolean touchesEdge() {
            return minX <= 2 || minY <= 2 || maxX >= TARGET_WIDTH - 3 || maxY >= TARGET_HEIGHT - 3;
        }

        Bounds withMargin(int margin) {
            return new Bounds(Math.max(0, minX - margin), Math.max(0, minY - margin),
                    Math.min(TARGET_WIDTH - 1, maxX + margin),
                    Math.min(TARGET_HEIGHT - 1, maxY + margin));
        }
    }
}
