package com.sgr792.gwo.client.render.scope;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.compat.IrisCompat;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Owns the complete OpenGL lifecycle of the authored magnified-scope stencil. */
public final class ScopeStencilRenderer {
    private static final Matrix4f IDENTITY_MATRIX = new Matrix4f();
    private static final ByteBuffer COLOR_MASK_BUFFER = org.lwjgl.BufferUtils.createByteBuffer(4);
    private static final Map<Integer, Attachment> ATTACHMENTS = new HashMap<>();

    private ScopeStencilRenderer() {}

    /**
     * Prepare the shared depth/stencil attachment before world rendering. NeoForge's
     * enableStencil recreates the target, so calling it while drawing an optic destroys
     * the world color we need to show through the lens. Separate depth and stencil
     * attachments are not supported by every driver; use the same packed main target
     * for magnified and reflex optics, regardless of which mode is used first.
     */
    public static void prepareMainTarget(RenderTarget target) {
        if (target != null && target.width > 0 && target.height > 0
                && !target.isStencilEnabled()) {
            target.enableStencil();
        }
    }

    public static float[] projectVertices(GltfModelCache.BakedGltfModel model, String nodeName,
                                          Matrix4f modelView, Matrix4f projection) {
        if (model != null && model.hasNativePose())
            throw new IllegalArgumentException("Protected ocular requires native stencil submission");
        if (model == null || model.boneMeshModel() == null || nodeName == null || nodeName.isBlank()) {
            return new float[0];
        }
        GltfModelCache.NodePathMatch match = model.nodePathMatch(nodeName);
        int vertexCount = 0;
        for (com.sgr792.gwo.client.model.bone.BoneMeshModel.Segment segment : match.segments()) {
            vertexCount += segment.vertices().size();
        }
        if (vertexCount < 3) return new float[0];

        float[] projected = new float[vertexCount * 3];
        int offset = 0;
        Vector4f clip = new Vector4f();
        for (com.sgr792.gwo.client.model.bone.BoneMeshModel.Segment segment : match.segments()) {
            com.sgr792.gwo.client.model.bone.BoneModelData bone = model.boneMeshModel().bone(segment.boneId());
            Matrix4f boneMatrix = bone == null ? IDENTITY_MATRIX : bone.bindGlobal();
            for (com.sgr792.gwo.client.model.bone.BoneVertex vertex : segment.vertices()) {
                clip.set(vertex.x(), vertex.y(), vertex.z(), 1.0F)
                        .mul(boneMatrix).mul(modelView).mul(projection);
                if (!Float.isFinite(clip.w) || Math.abs(clip.w) < 1.0E-6F) continue;
                projected[offset++] = clip.x / clip.w;
                projected[offset++] = clip.y / clip.w;
                projected[offset++] = clip.z / clip.w;
            }
        }
        if (offset < 9) return new float[0];
        return offset == projected.length ? projected : Arrays.copyOf(projected, offset);
    }

    public static boolean intersectsViewport(float[] projectedVertices) {
        if (projectedVertices == null || projectedVertices.length < 9) return false;
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (int offset = 0; offset + 2 < projectedVertices.length; offset += 3) {
            float x = projectedVertices[offset];
            float y = projectedVertices[offset + 1];
            if (!Float.isFinite(x) || !Float.isFinite(y)) continue;
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        float margin = 0.05F;
        return minX <= 1.0F + margin && maxX >= -1.0F - margin
                && minY <= 1.0F + margin && maxY >= -1.0F - margin;
    }

    public static Target nativeTarget(GltfModelCache.BakedGltfModel model, String node,
                                      Matrix4f modelView, Matrix4f projection, boolean hybrid) {
        if (model == null || !model.hasNativePose() || node == null || node.isBlank()) return null;
        if (!NativeScopeMask.hasSurface(model, node)) return null;
        Matrix4f viewCopy = new Matrix4f(modelView), projectionCopy = new Matrix4f(projection);
        return new Target(null, hybrid, () -> NativeScopeMask.draw(model, node, viewCopy, projectionCopy));
    }

    public static Pass begin(Target target, GunRenderContext context, boolean insideOcular) {
        return begin(target, insideOcular, context.buffers());
    }

    static Pass begin(Target target, boolean insideOcular) {
        return begin(target, insideOcular, null);
    }

    private static Pass begin(Target target, boolean insideOcular, MultiBufferSource buffers) {
        if (target == null || target.nativeMask() == null
                && (target.projectedVertices() == null || target.projectedVertices().length < 9)) {
            return null;
        }
        IrisCompat.flush(buffers);
        int framebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (framebuffer == 0) return null;

        boolean stencilEnabled = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
        boolean depthEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean cullEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        boolean rasterizerDiscardEnabled = GL11.glIsEnabled(GL30.GL_RASTERIZER_DISCARD);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        COLOR_MASK_BUFFER.clear();
        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, COLOR_MASK_BUFFER);
        boolean colorMaskR = COLOR_MASK_BUFFER.get(0) != 0;
        boolean colorMaskG = COLOR_MASK_BUFFER.get(1) != 0;
        boolean colorMaskB = COLOR_MASK_BUFFER.get(2) != 0;
        boolean colorMaskA = COLOR_MASK_BUFFER.get(3) != 0;
        int clearStencil = GL11.glGetInteger(GL11.GL_STENCIL_CLEAR_VALUE);
        int stencilWriteMask = GL11.glGetInteger(GL11.GL_STENCIL_WRITEMASK);
        int stencilFunc = GL11.glGetInteger(GL11.GL_STENCIL_FUNC);
        int stencilRef = GL11.glGetInteger(GL11.GL_STENCIL_REF);
        int stencilValueMask = GL11.glGetInteger(GL11.GL_STENCIL_VALUE_MASK);
        int stencilFail = GL11.glGetInteger(GL11.GL_STENCIL_FAIL);
        int stencilDepthFail = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_FAIL);
        int stencilDepthPass = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_PASS);

        boolean attachedStencil = false;
        int previousRenderbuffer = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);
        int stencilType = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER,
                GL30.GL_STENCIL_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        if (stencilType == GL11.GL_NONE) {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (main == null || main.width <= 0 || main.height <= 0) return null;
            Attachment attachment = ATTACHMENTS.computeIfAbsent(framebuffer,
                    ignored -> new Attachment(GL30.glGenRenderbuffers(), 0, 0));
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, attachment.renderbuffer());
            if (attachment.width() != main.width || attachment.height() != main.height) {
                GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL30.GL_STENCIL_INDEX8,
                        main.width, main.height);
                attachment = new Attachment(attachment.renderbuffer(), main.width, main.height);
                ATTACHMENTS.put(framebuffer, attachment);
            }
            GL30.glFramebufferRenderbuffer(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_STENCIL_ATTACHMENT,
                    GL30.GL_RENDERBUFFER, attachment.renderbuffer());
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, previousRenderbuffer);
            if (GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                GL30.glFramebufferRenderbuffer(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_STENCIL_ATTACHMENT,
                        GL30.GL_RENDERBUFFER, 0);
                return null;
            }
            attachedStencil = true;
        }

        Pass pass = new Pass(framebuffer, attachedStencil,
                stencilEnabled, depthEnabled, cullEnabled, scissorEnabled, rasterizerDiscardEnabled,
                depthMask, colorMaskR, colorMaskG, colorMaskB, colorMaskA,
                clearStencil, stencilWriteMask, stencilFunc, stencilRef,
                stencilValueMask, stencilFail, stencilDepthFail, stencilDepthPass);
        try {
            com.mojang.blaze3d.platform.GlStateManager._disableScissorTest();
            GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
            GL11.glEnable(GL11.GL_STENCIL_TEST);
            GL11.glStencilMask(0xFF);
            GL11.glClearStencil(0);
            GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);
            GL11.glStencilFunc(GL11.GL_ALWAYS, 1, 0xFF);
            GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_REPLACE);
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest();
            if (target.nativeMask() != null) {
                if (!NativeScopeMask.drawVisible(target.nativeMask())) {
                    end(pass);
                    return null;
                }
            } else draw(target.projectedVertices());

            RenderSystem.colorMask(colorMaskR, colorMaskG, colorMaskB, colorMaskA);
            RenderSystem.depthMask(depthMask);
            if (depthEnabled) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cullEnabled) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (scissorEnabled) com.mojang.blaze3d.platform.GlStateManager._enableScissorTest();
            else com.mojang.blaze3d.platform.GlStateManager._disableScissorTest();
            if (rasterizerDiscardEnabled) GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);
            applyMode(insideOcular);
            return pass;
        } catch (Throwable failure) {
            end(pass);
            throw failure;
        }
    }

    public static void hold(Pass pass, GunRenderContext context, boolean insideOcular) {
        if (pass == null) return;
        IrisCompat.flush(context.buffers());
        restoreNonStencilState(pass);
        applyMode(insideOcular);
    }

    public static void suspend(Pass pass, GunRenderContext context) {
        if (pass == null) return;
        IrisCompat.flush(context.buffers());
        restoreStencilState(pass);
        restoreNonStencilState(pass);
    }

    public static boolean resume(Pass pass, GunRenderContext context, boolean insideOcular) {
        if (pass == null) return false;
        IrisCompat.flush(context.buffers());
        if (GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) != pass.framebuffer()) return false;
        applyMode(insideOcular);
        return true;
    }

    public static void applyMode(boolean insideOcular) {
        GL11.glEnable(GL11.GL_STENCIL_TEST);
        GL11.glStencilMask(0x00);
        GL11.glStencilFunc(insideOcular ? GL11.GL_EQUAL : GL11.GL_NOTEQUAL, 1, 0xFF);
        GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);
    }

    public static void end(Pass pass, GunRenderContext context) {
        if (pass == null) return;
        IrisCompat.flush(context.buffers());
        end(pass);
    }

    static void end(Pass pass) {
        if (pass == null) return;
        restoreStencilState(pass);
        restoreNonStencilState(pass);
        if (pass.attachedStencil()) {
            int currentFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, pass.framebuffer());
            GL30.glFramebufferRenderbuffer(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_STENCIL_ATTACHMENT,
                    GL30.GL_RENDERBUFFER, 0);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, currentFramebuffer);
        }
    }

    public static void clearAttachmentsOnRenderThread() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(ScopeStencilRenderer::clearAttachmentsOnRenderThread);
            return;
        }
        for (Attachment attachment : ATTACHMENTS.values()) {
            if (attachment.renderbuffer() > 0) GL30.glDeleteRenderbuffers(attachment.renderbuffer());
        }
        ATTACHMENTS.clear();
        NativeScopeMask.clear();
    }

    private static void draw(float[] projectedVertices) {
        if (projectedVertices == null || projectedVertices.length < 9) return;
        RenderSystem.disableCull();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionShader);
        try {
            BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,
                    DefaultVertexFormat.POSITION);
            for (int offset = 0; offset + 2 < projectedVertices.length; offset += 3) {
                buffer.addVertex(IDENTITY_MATRIX, projectedVertices[offset],
                        projectedVertices[offset + 1], projectedVertices[offset + 2]);
            }
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.enableCull();
        }
    }

    private static void restoreStencilState(Pass pass) {
        GL11.glStencilMask(pass.stencilWriteMask());
        GL11.glStencilFunc(pass.stencilFunc(), pass.stencilRef(), pass.stencilValueMask());
        GL11.glStencilOp(pass.stencilFail(), pass.stencilDepthFail(), pass.stencilDepthPass());
        GL11.glClearStencil(pass.clearStencil());
        if (pass.stencilEnabled()) GL11.glEnable(GL11.GL_STENCIL_TEST); else GL11.glDisable(GL11.GL_STENCIL_TEST);
    }

    private static void restoreNonStencilState(Pass pass) {
        RenderSystem.colorMask(pass.colorMaskR(), pass.colorMaskG(), pass.colorMaskB(), pass.colorMaskA());
        RenderSystem.depthMask(pass.depthMask());
        if (pass.depthEnabled()) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
        if (pass.cullEnabled()) RenderSystem.enableCull(); else RenderSystem.disableCull();
        if (pass.scissorEnabled()) com.mojang.blaze3d.platform.GlStateManager._enableScissorTest();
        else com.mojang.blaze3d.platform.GlStateManager._disableScissorTest();
        if (pass.rasterizerDiscardEnabled()) GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);
        else GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
    }

    public record Target(float[] projectedVertices, boolean hybrid, Runnable nativeMask) {
        public Target(float[] projectedVertices, boolean hybrid) { this(projectedVertices, hybrid, null); }
    }

    public record Pass(int framebuffer,
                       boolean attachedStencil,
                       boolean stencilEnabled,
                       boolean depthEnabled,
                       boolean cullEnabled,
                       boolean scissorEnabled,
                       boolean rasterizerDiscardEnabled,
                       boolean depthMask,
                       boolean colorMaskR,
                       boolean colorMaskG,
                       boolean colorMaskB,
                       boolean colorMaskA,
                       int clearStencil,
                       int stencilWriteMask,
                       int stencilFunc,
                       int stencilRef,
                       int stencilValueMask,
                       int stencilFail,
                       int stencilDepthFail,
                       int stencilDepthPass) {}

    private record Attachment(int renderbuffer, int width, int height) {}
}
