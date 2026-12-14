package com.sgr792.gwo.client.render.scope;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Depth on the same hand framebuffer immediately before and after opaque geometry. */
final class ThermalForegroundDepth {
    private final int[] viewport = new int[4];
    private final int[] textures = new int[2];
    private int framebuffer, x, y, width, height, allocatedWidth, allocatedHeight;
    private boolean ready;

    void resetFrame() {
        framebuffer = 0;
        ready = false;
    }

    void begin(ScopeStencilRenderer.Target target) {
        resetFrame();
        if (target == null) return;
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        int w = viewport[2], h = viewport[3];
        if (w <= 0 || h <= 0) return;
        x = y = 0;
        width = w;
        height = h;
        // Protected oculars submit their stencil natively. For ordinary assets copy
        // only the lens footprint, with a one-pixel margin for rasterization.
        float[] vertices = target.projectedVertices();
        if (vertices != null) {
            float left = 1, right = -1, bottom = 1, top = -1;
            for (int i = 0; i + 2 < vertices.length; i += 3) {
                left = Math.min(left, vertices[i]);
                right = Math.max(right, vertices[i]);
                bottom = Math.min(bottom, vertices[i + 1]);
                top = Math.max(top, vertices[i + 1]);
            }
            if (left > right || bottom > top || left > 1 || right < -1 || bottom > 1 || top < -1) return;
            x = Math.max(0, (int) Math.floor((Math.max(-1, left) + 1) * 0.5 * w) - 1);
            y = Math.max(0, (int) Math.floor((Math.max(-1, bottom) + 1) * 0.5 * h) - 1);
            width = Math.min(w, (int) Math.ceil((Math.min(1, right) + 1) * 0.5 * w) + 1) - x;
            height = Math.min(h, (int) Math.ceil((Math.min(1, top) + 1) * 0.5 * h) + 1) - y;
        }
        framebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (framebuffer != 0) copy(false);
    }

    void finish() {
        // Iris may bind a different draw FBO for the hand material. Read the same
        // shared depth attachment through the original framebuffer for both snapshots.
        if (framebuffer == 0 || ready) return;
        copy(true);
        ready = true;
    }

    boolean ready() { return ready; }

    private void copy(boolean after) {
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            if (width > allocatedWidth || height > allocatedHeight) {
                allocatedWidth = (Math.max(width, allocatedWidth) + 31) & ~31;
                allocatedHeight = (Math.max(height, allocatedHeight) + 31) & ~31;
                for (int i = 0; i < textures.length; i++) {
                    if (textures[i] == 0) textures[i] = GL11.glGenTextures();
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[i]);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                    GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT32F, allocatedWidth,
                            allocatedHeight, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, 0L);
                }
            }
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[after ? 1 : 0]);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, viewport[0] + x, viewport[1] + y, width, height);
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, binding);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        }
    }

    void bind(ShaderInstance shader, boolean late, int fallbackDepth) {
        RenderSystem.setShaderTexture(4, late ? textures[0] : fallbackDepth);
        RenderSystem.setShaderTexture(5, late ? textures[1] : fallbackDepth);
        shader.safeGetUniform("HandDepthRegion").set(late ? (float) viewport[2] : 0F, (float) viewport[3], (float) x, (float) y);
    }

    void close() {
        for (int i = 0; i < textures.length; i++) {
            if (textures[i] != 0) GL11.glDeleteTextures(textures[i]);
            textures[i] = 0;
        }
        allocatedWidth = allocatedHeight = 0;
        resetFrame();
    }
}
