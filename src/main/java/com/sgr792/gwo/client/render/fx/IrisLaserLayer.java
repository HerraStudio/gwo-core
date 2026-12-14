package com.sgr792.gwo.client.render.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.sgr792.gwo.client.render.gpu.GwoShaders;
import com.sgr792.gwo.client.runtime.RuntimeBonePoseCache;
import com.sgr792.gwo.compat.IrisCompat;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** Rasterize against live hand depth/stencil, then composite after Iris water and tonemapping. */
public final class IrisLaserLayer {
    private static int framebuffer;
    private static int texture;
    private static int width;
    private static int height;
    private static long frame = Long.MIN_VALUE;
    private static boolean pending;
    private static boolean capturing;

    private IrisLaserLayer() {}

    public static boolean capturing() { return capturing; }

    public static Capture begin() {
        if (capturing || GwoShaders.laserLayer() == null || !IrisCompat.isShaderPackInUse()
                || IrisCompat.isRenderingShadowPass()) return null;
        return begin(RuntimeBonePoseCache.frameIndex());
    }

    static Capture begin(long currentFrame) {
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        if (previousDraw == 0) return null;
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        if (viewport[0] != 0 || viewport[1] != 0 || viewport[2] <= 0 || viewport[3] <= 0) return null;
        Attachment depth = attachment(GL30.GL_DEPTH_ATTACHMENT);
        Attachment stencil = attachment(GL30.GL_STENCIL_ATTACHMENT);
        if (depth.name() == 0) return null;
        ensureSize(viewport[2], viewport[3]);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
        attach(GL30.GL_DEPTH_ATTACHMENT, depth);
        attach(GL30.GL_STENCIL_ATTACHMENT, stencil);
        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        if (GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
            return null;
        }
        if (frame != currentFrame) {
            boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
            ByteBuffer mask = org.lwjgl.BufferUtils.createByteBuffer(4);
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glColorMask(true, true, true, true);
            // Never clear the borrowed depth/stencil attachment: it still belongs to Iris.
            GL30.glClearBufferfv(GL11.GL_COLOR, 0, new float[] {0, 0, 0, 0});
            GL11.glColorMask(mask.get(0) != 0, mask.get(1) != 0, mask.get(2) != 0, mask.get(3) != 0);
            if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);
            frame = currentFrame;
        }
        capturing = true;
        pending = true;
        return new Capture(previousDraw, previousRead);
    }

    private static Attachment attachment(int slot) {
        int type = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, slot,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        int name = type == GL11.GL_NONE ? 0 : GL30.glGetFramebufferAttachmentParameteri(
                GL30.GL_DRAW_FRAMEBUFFER, slot, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        return new Attachment(type, name);
    }

    private static void attach(int slot, Attachment attachment) {
        if (attachment.type() == GL30.GL_RENDERBUFFER) {
            GL30.glFramebufferRenderbuffer(GL30.GL_DRAW_FRAMEBUFFER, slot, GL30.GL_RENDERBUFFER, attachment.name());
        } else {
            GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, slot, GL11.GL_TEXTURE_2D, attachment.name(), 0);
        }
    }

    private static void ensureSize(int w, int h) {
        if (texture != 0 && width == w && height == h) return;
        if (framebuffer == 0) framebuffer = GL30.glGenFramebuffers();
        if (texture != 0) GL11.glDeleteTextures(texture);
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
        GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL11.GL_TEXTURE_2D, texture, 0);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        width = w;
        height = h;
        frame = Long.MIN_VALUE;
        pending = false;
    }

    /** Runs before GUI; the frame-post call is a fallback for hidden GUI / non-GUI frames. */
    public static void composite() {
        if (!pending || capturing) return;
        pending = false;
        if (frame != RuntimeBonePoseCache.frameIndex() || !IrisCompat.isShaderPackInUse()
                || IrisCompat.isRenderingShadowPass()) return;
        var target = Minecraft.getInstance().getMainRenderTarget();
        if (target == null || GwoShaders.laserLayer() == null) return;
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean stencil = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        ByteBuffer colorMask = org.lwjgl.BufferUtils.createByteBuffer(4);
        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMask);
        int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcA = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstA = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        int sampler = RenderSystem.getShaderTexture(0);
        var shader = RenderSystem.getShader();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        RenderSystem.getModelViewStack().pushMatrix();
        try {
            target.bindWrite(true);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            RenderSystem.disableCull();
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.enableBlend();
            // The capture texture already contains RGB multiplied by coverage.
            RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            RenderSystem.setShader(GwoShaders::laserLayer);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.getModelViewStack().identity();
            RenderSystem.applyModelViewMatrix();
            var vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                    DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            vertices.addVertex(-1, -1, 0).setColor(255, 255, 255, 255).setUv(0, 0).setUv2(240, 240);
            vertices.addVertex(1, -1, 0).setColor(255, 255, 255, 255).setUv(1, 0).setUv2(240, 240);
            vertices.addVertex(1, 1, 0).setColor(255, 255, 255, 255).setUv(1, 1).setUv2(240, 240);
            vertices.addVertex(-1, 1, 0).setColor(255, 255, 255, 255).setUv(0, 1).setUv2(240, 240);
            BufferUploader.drawWithShader(vertices.buildOrThrow());
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, sorting);
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, sampler);
            RenderSystem.blendFuncSeparate(src, dst, srcA, dstA);
            if (!blend) RenderSystem.disableBlend();
            if (cull) RenderSystem.enableCull();
            RenderSystem.colorMask(colorMask.get(0) != 0, colorMask.get(1) != 0,
                    colorMask.get(2) != 0, colorMask.get(3) != 0);
            if (depth) RenderSystem.enableDepthTest();
            RenderSystem.depthMask(depthMask);
            if (stencil) GL11.glEnable(GL11.GL_STENCIL_TEST);
            if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        }
    }

    private record Attachment(int type, int name) {}

    static void destroy() {
        if (framebuffer != 0) GL30.glDeleteFramebuffers(framebuffer);
        if (texture != 0) GL11.glDeleteTextures(texture);
        framebuffer = texture = width = height = 0;
        frame = Long.MIN_VALUE;
        pending = capturing = false;
    }

    public static final class Capture implements AutoCloseable {
        private final int draw, read;
        private Capture(int draw, int read) { this.draw = draw; this.read = read; }
        @Override public void close() {
            capturing = false;
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        }
    }
}
