package com.sgr792.gwo.client.render.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

/** TextureTarget allocation/clear can change viewport, texture and clear state. */
final class FlashlightFramebufferState implements AutoCloseable {
    private final boolean scissor=GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
    private final int read=GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
    private final int draw=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
    private final int active=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    private final int texture=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    private final int[] viewport=new int[4], scissorBox=new int[4];
    private final float[] clear=new float[4];
    private final double clearDepth=GL11.glGetDouble(GL11.GL_DEPTH_CLEAR_VALUE);
    private final boolean depthMask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
    private final java.nio.ByteBuffer colorMask=org.lwjgl.BufferUtils.createByteBuffer(4);
    FlashlightFramebufferState() {
        GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX,scissorBox);
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE,clear);
        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK,colorMask);
        // Clears and framebuffer blits must cover the entire target. Keep RenderSystem state in sync.
        RenderSystem.disableScissor();
    }
    @Override public void close() {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw);
        RenderSystem.viewport(viewport[0],viewport[1],viewport[2],viewport[3]);
        RenderSystem.activeTexture(active); RenderSystem.bindTexture(texture);
        RenderSystem.clearColor(clear[0],clear[1],clear[2],clear[3]); RenderSystem.clearDepth(clearDepth);
        RenderSystem.depthMask(depthMask);
        RenderSystem.colorMask(colorMask.get(0)!=0,colorMask.get(1)!=0,colorMask.get(2)!=0,colorMask.get(3)!=0);
        if (scissor) {
            RenderSystem.enableScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
        } else RenderSystem.disableScissor();
    }
}
