package com.sgr792.gwo.client.render.fx;

import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sgr792.gwo.client.render.IrisExtendRT;
import com.sgr792.gwo.client.render.delayed.Stage;
import com.sgr792.gwo.client.render.delayed.Task;
import com.sgr792.gwo.compat.IrisCompat;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import static org.lwjgl.opengl.GL11C.GL_ONE;
import static org.lwjgl.opengl.GL11C.GL_SRC_ALPHA;

public final class IrisGunPostRenderer {
    private static boolean shouldRender;
    private static boolean initialized;

    private IrisGunPostRenderer() {}

    public static void init() {
        if (initialized) return;
        Stage.LOWEST.addTask(new Task(event -> onRender()).forever());
        initialized = true;
    }

    public static void markFirstPersonGunRendered() {
        if (IrisCompat.isShaderPackInUse() && IrisGunPostShader.isOK() && !IrisCompat.isRenderingShadowPass()) {
            shouldRender = true;
        }
    }

    private static void onRender() {
        if (shouldRender && IrisExtendRT.textureId != -1) {
            if (IrisExtendRT.dirty) {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GL_SRC_ALPHA, GL_ONE);
                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);
                GL20.glUseProgram(IrisGunPostShader.programId);
                RenderSystem.activeTexture(GL13.GL_TEXTURE0);
                RenderSystem.bindTexture(IrisExtendRT.textureId);
                Uniform.uploadInteger(IrisGunPostShader.muzzleLightContributionSamplerLoc, 0);
                GL30.glBindVertexArray(IrisGunPostShader.vaoId);
                GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
                IrisExtendRT.clearMuzzleTexture();
                GL30.glBindVertexArray(0);
                ProgramManager.glUseProgram(0);
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.defaultBlendFunc();
                RenderSystem.activeTexture(GL13.GL_TEXTURE0);
                RenderSystem.bindTexture(0);
                Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            }
            shouldRender = false;
        } else {
            IrisExtendRT.clearMuzzleTexture();
        }
    }
}
