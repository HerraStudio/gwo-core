package com.sgr792.gwo.client.render.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

public final class FabulousDepthTextureHandler {
    private static TextureTarget fabulousDepthMergeTarget;
    private static boolean updateFrame;

    private FabulousDepthTextureHandler() {
    }

    public static void update(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER
                || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            return;
        }
        if (updateFrame && Minecraft.useShaderTransparency() && FabulousMergeDepthShader.isOK()) {
            mergeDepth(event);
        }
        updateFrame = false;
    }

    public static void mergeDepthThisFrame() {
        updateFrame = true;
    }

    public static int getDepthTextureId() {
        if (Minecraft.useShaderTransparency() && fabulousDepthMergeTarget != null) {
            return fabulousDepthMergeTarget.getColorTextureId();
        }
        return Minecraft.getInstance().getMainRenderTarget().getDepthTextureId();
    }

    private static void mergeDepth(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LevelRenderer levelRenderer = event.getLevelRenderer();
        RenderTarget main = minecraft.getMainRenderTarget();
        RenderTarget translucentTarget = levelRenderer.getTranslucentTarget();
        RenderTarget itemEntityTarget = levelRenderer.getItemEntityTarget();
        RenderTarget particlesTarget = levelRenderer.getParticlesTarget();
        RenderTarget cloudsTarget = levelRenderer.getCloudsTarget();
        RenderTarget weatherTarget = levelRenderer.getWeatherTarget();
        if (translucentTarget == null || itemEntityTarget == null || particlesTarget == null
                || cloudsTarget == null || weatherTarget == null) {
            return;
        }
        Window window = minecraft.getWindow();
        int width = window.getWidth();
        int height = window.getHeight();
        if (fabulousDepthMergeTarget == null) {
            fabulousDepthMergeTarget = new TextureTarget(width, height, false, true);
        } else if (fabulousDepthMergeTarget.width != width || fabulousDepthMergeTarget.height != height) {
            fabulousDepthMergeTarget.resize(width, height, true);
        }

        fabulousDepthMergeTarget.bindWrite(false);
        GL20.glUseProgram(FabulousMergeDepthShader.programId);
        bindDepth(0, main.getDepthTextureId(), FabulousMergeDepthShader.mainDepthLoc);
        bindDepth(1, translucentTarget.getDepthTextureId(), FabulousMergeDepthShader.translucentDepthLoc);
        bindDepth(2, itemEntityTarget.getDepthTextureId(), FabulousMergeDepthShader.itemDepthLoc);
        bindDepth(3, particlesTarget.getDepthTextureId(), FabulousMergeDepthShader.particlesDepthLoc);
        bindDepth(4, cloudsTarget.getDepthTextureId(), FabulousMergeDepthShader.cloudsDepthLoc);
        bindDepth(5, weatherTarget.getDepthTextureId(), FabulousMergeDepthShader.weatherDepthLoc);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        GL30.glBindVertexArray(FabulousMergeDepthShader.vaoId);
        GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
        GL30.glBindVertexArray(0);
        ProgramManager.glUseProgram(0);
        for (int i = 0; i <= 5; i++) {
            RenderSystem.activeTexture(GL13.GL_TEXTURE0 + i);
            RenderSystem.bindTexture(0);
        }
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    private static void bindDepth(int unit, int texture, int location) {
        RenderSystem.activeTexture(GL13.GL_TEXTURE0 + unit);
        RenderSystem.bindTexture(texture);
        Uniform.uploadInteger(location, unit);
    }
}
