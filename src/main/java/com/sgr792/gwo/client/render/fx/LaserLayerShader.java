package com.sgr792.gwo.client.render.fx;

import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Owns only the laser capture/composite program, never an Iris material framebuffer.
 * Iris injects into ShaderInstance.apply/clear to disable color writes for unknown world
 * shaders (or bind its default framebuffer when allowed). Neither behavior is correct for
 * our private offscreen target. Override both entry points without calling those base methods.
 */
public final class LaserLayerShader extends ShaderInstance {
    private int previousProgram;
    private int previousActiveTexture;
    private int previousTexture;
    private boolean applied;
    private final int samplerLocation;

    public LaserLayerShader(ResourceProvider resources) throws IOException {
        super(resources, ResourceLocation.fromNamespaceAndPath("gwo", "laser_layer"),
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
        samplerLocation = GL20.glGetUniformLocation(getId(), "Sampler0");
    }

    @Override public void apply() {
        if (applied) clear();
        previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        previousActiveTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        RenderSystem.bindTexture(RenderSystem.getShaderTexture(0));
        ProgramManager.glUseProgram(getId());
        if (samplerLocation >= 0) GL20.glUniform1i(samplerLocation, 0);
        if (MODEL_VIEW_MATRIX != null) MODEL_VIEW_MATRIX.upload();
        if (PROJECTION_MATRIX != null) PROJECTION_MATRIX.upload();
        applied = true;
    }

    @Override public void clear() {
        if (!applied) return;
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(previousTexture);
        RenderSystem.activeTexture(previousActiveTexture);
        ProgramManager.glUseProgram(previousProgram);
        applied = false;
    }
}
