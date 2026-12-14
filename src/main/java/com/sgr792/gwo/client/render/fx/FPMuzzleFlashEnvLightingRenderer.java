package com.sgr792.gwo.client.render.fx;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sgr792.gwo.client.camera.GunWeaponStatus;
import com.sgr792.gwo.client.render.delayed.Stage;
import com.sgr792.gwo.client.render.delayed.Task;
import com.sgr792.gwo.compat.IrisCompat;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import static org.lwjgl.opengl.GL11C.GL_ONE;
import static org.lwjgl.opengl.GL11C.GL_SRC_ALPHA;

public final class FPMuzzleFlashEnvLightingRenderer {
    private static boolean shouldDraw;
    private static float progress;
    private static boolean initialized;

    private FPMuzzleFlashEnvLightingRenderer() {
    }

    public static void init() {
        if (initialized) return;
        Stage.HIGH.addTask(new Task(event -> onRender()).forever());
        initialized = true;
    }

    public static void handleProgress(RenderFrameEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.options.getCameraType().isFirstPerson()) {
            shouldDraw = false;
            progress = 0.0F;
            return;
        }
        GunWeaponStatus status = GunWeaponStatus.INSTANCE;
        progress = envLightingProgress(IrisCompat.isShaderPackInUse(), status.isHoldingGun(), status.secondsFromLastShoot(),
                status.muzzleFlashIntensity());
        shouldDraw = progress > 0.0F;
        if (shouldDraw) {
            FabulousDepthTextureHandler.mergeDepthThisFrame();
        }
    }

    static float envLightingProgress(boolean shaderPackInUse, boolean holdingGun, float secondsFromLastShoot,
                                     float muzzleFlashIntensity) {
        if (!holdingGun || muzzleFlashIntensity <= 0.0F || secondsFromLastShoot > 0.05F) {
            return 0.0F;
        }
        return 0.05F - secondsFromLastShoot;
    }

    private static void onRender() {
        if (!shouldDraw || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        handleEffect(progress * 3.0F);
    }

    private static void handleEffect(float intensity) {
        if (intensity <= 0.0F || !MuzzleFlashEnvShader.isOK()) return;
        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL_SRC_ALPHA, GL_ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        GL20.glUseProgram(MuzzleFlashEnvShader.programId);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(FabulousDepthTextureHandler.getDepthTextureId());
        float cameraFar = minecraft.gameRenderer.getDepthFar();
        Uniform.uploadInteger(MuzzleFlashEnvShader.gdepthLoc, 0);
        GL20.glUniform1f(MuzzleFlashEnvShader.flashIntensityLoc, intensity);
        GL20.glUniform1f(MuzzleFlashEnvShader.minDepthLoc, IrisCompat.isShaderPackInUse() ? 0.15F : 0.0F);
        GL20.glUniform1f(MuzzleFlashEnvShader.maxDepthLoc, 12.0F);
        GL20.glUniform1f(MuzzleFlashEnvShader.lightRadiusLoc, 9.5F);
        GL20.glUniform1f(MuzzleFlashEnvShader.cameraNFLoc, 0.1F * cameraFar);
        GL20.glUniform1f(MuzzleFlashEnvShader.cameraN_FLoc, 0.05F + cameraFar);
        GL20.glUniform1f(MuzzleFlashEnvShader.cameraNFDistLoc, cameraFar - 0.05F);
        GL20.glUniform1f(MuzzleFlashEnvShader.aspectRatioLoc, (float) window.getWidth() / (float) window.getHeight());
        GL20.glUniform2f(MuzzleFlashEnvShader.texelSizeLoc, 1.0F / window.getWidth(), 1.0F / window.getHeight());
        GL20.glUniform1i(MuzzleFlashEnvShader.isFabulousModeLoc, Minecraft.useShaderTransparency() ? 1 : 0);
        GL30.glBindVertexArray(MuzzleFlashEnvShader.vaoId);
        GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
        GL30.glBindVertexArray(0);
        ProgramManager.glUseProgram(0);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(0);
    }
}
