package com.sgr792.gwo.client.hud;

import com.mojang.blaze3d.vertex.*;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** One immediate submission for adjacent reticle pieces sharing a texture and shader color. */
final class CrosshairQuadBatch {
    static BufferBuilder begin(ResourceLocation texture) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
    }

    /** Rotate about the pixel centre without allocating four pose stack entries and quaternions. */
    static void rotated(VertexConsumer out, Matrix4f pose, float cx, float cy, int turn,
                        float left, float top, float width, float height,
                        float u0, float v0, float u1, float v1) {
        int dx = turn == 0 ? 1 : turn == 2 ? -1 : 0;
        int dy = turn == 1 ? 1 : turn == 3 ? -1 : 0;
        float x = cx + dx * left - dy * top;
        float y = cy + dy * left + dx * top;
        float x1 = x - dy * height;
        float y1 = y + dx * height;
        out.addVertex(pose, x, y, 0).setUv(u0, v0);
        out.addVertex(pose, x1, y1, 0).setUv(u0, v1);
        out.addVertex(pose, x1 + dx * width, y1 + dy * width, 0).setUv(u1, v1);
        out.addVertex(pose, x + dx * width, y + dy * width, 0).setUv(u1, v0);
    }

    static void end(BufferBuilder buffer) {
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }
}
