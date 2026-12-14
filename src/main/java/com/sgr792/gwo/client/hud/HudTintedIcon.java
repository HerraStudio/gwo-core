package com.sgr792.gwo.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** Collects disjoint selector icons so each original shader submits just one batch. */
final class HudTintedIcon {
    private ResourceLocation[] spriteIds = new ResourceLocation[8];
    private int[] placements = new int[spriteIds.length * 3];
    private boolean[] selected = new boolean[spriteIds.length];
    private int count;

    void begin() {
        count = 0;
    }

    void add(ResourceLocation id, int x, int y, int size, boolean active) {
        if (count == spriteIds.length) {
            spriteIds = Arrays.copyOf(spriteIds, count * 2);
            placements = Arrays.copyOf(placements, spriteIds.length * 3);
            selected = Arrays.copyOf(selected, spriteIds.length);
        }
        spriteIds[count] = id;
        selected[count] = active;
        int slot = count++ * 3;
        placements[slot] = x;
        placements[slot + 1] = y;
        placements[slot + 2] = size;
    }

    void draw(GuiGraphics graphics, float brightness) {
        drawGroup(graphics.pose().last().pose(), brightness, false);
        drawGroup(graphics.pose().last().pose(), brightness, true);
    }

    private void drawGroup(Matrix4f matrix, float brightness, boolean active) {
        var sprites = Minecraft.getInstance().getGuiSprites();
        BufferBuilder vertices = null;
        for (int i = 0; i < count; i++) {
            if (selected[i] != active) continue;
            var sprite = sprites.getSprite(spriteIds[i]);
            if (vertices == null) {
                RenderSystem.setShaderTexture(0, sprite.atlasLocation());
                if (active) {
                    RenderSystem.setShader(GameRenderer::getPositionTexShader);
                    vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
                } else {
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                }
            }
            int x = placements[i * 3];
            int y = placements[i * 3 + 1];
            int size = placements[i * 3 + 2];
            vertex(vertices, matrix, x, y, sprite.getU0(), sprite.getV0(), brightness, active);
            vertex(vertices, matrix, x, y + size, sprite.getU0(), sprite.getV1(), brightness, active);
            vertex(vertices, matrix, x + size, y + size, sprite.getU1(), sprite.getV1(), brightness, active);
            vertex(vertices, matrix, x + size, y, sprite.getU1(), sprite.getV0(), brightness, active);
        }
        if (vertices != null) BufferUploader.drawWithShader(vertices.buildOrThrow());
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, int x, int y,
                               float u, float v, float brightness, boolean active) {
        var vertex = vertices.addVertex(matrix, x, y, 0).setUv(u, v);
        if (!active) vertex.setColor(brightness, brightness, brightness, 1.0F);
    }
}
