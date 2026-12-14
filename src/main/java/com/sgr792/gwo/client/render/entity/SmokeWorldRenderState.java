package com.sgr792.gwo.client.render.entity;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** Isolate the late world pass from preceding scope/entity shader state. */
final class SmokeWorldRenderState implements AutoCloseable {
    private final Matrix4f projection=new Matrix4f(RenderSystem.getProjectionMatrix());
    private final VertexSorting sorting=RenderSystem.getVertexSorting();
    private final int draw=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
    private final int read=GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
    private final int[] viewport=new int[4];
    private final java.nio.ByteBuffer colorMask=org.lwjgl.BufferUtils.createByteBuffer(4);
    private final boolean stencil=GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
    private final boolean scissor=GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
    private final boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
    private final boolean blend=GL11.glIsEnabled(GL11.GL_BLEND);
    private final boolean cull=GL11.glIsEnabled(GL11.GL_CULL_FACE);
    private final boolean depthMask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
    private final int depthFunc=GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
    private final int src=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),dst=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
    private final int srcA=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),dstA=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
    private final net.minecraft.client.renderer.ShaderInstance shader=RenderSystem.getShader();
    SmokeWorldRenderState(Matrix4f worldProjection) {
        GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK,colorMask);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(worldProjection),VertexSorting.DISTANCE_TO_ORIGIN);
    }
    @Override public void close() {
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection,sorting);
        RenderSystem.setShader(()->shader);
        RenderSystem.blendFuncSeparate(src,dst,srcA,dstA);
        if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
        if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
        if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
        RenderSystem.depthFunc(depthFunc);
        RenderSystem.depthMask(depthMask);
        RenderSystem.colorMask(colorMask.get(0)!=0,colorMask.get(1)!=0,colorMask.get(2)!=0,colorMask.get(3)!=0);
        if(stencil)GL11.glEnable(GL11.GL_STENCIL_TEST);
        if(scissor)GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);
        RenderSystem.viewport(viewport[0],viewport[1],viewport[2],viewport[3]);
    }
}
