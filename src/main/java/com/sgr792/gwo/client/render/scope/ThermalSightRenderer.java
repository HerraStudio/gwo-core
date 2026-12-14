package com.sgr792.gwo.client.render.scope;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.camera.GunWeaponStatus;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.client.render.gpu.GwoShaders;
import com.sgr792.gwo.compat.IrisCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import java.util.ArrayList;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** A world-space heat silhouette and a pre-hand world snapshot, composited inside the real lens stencil. */
@EventBusSubscriber(modid = "gwo", value = Dist.CLIENT)
public final class ThermalSightRenderer {
    private static TextureTarget bodies;
    private static TextureTarget scene;
    private static final ThermalForegroundDepth foreground = new ThermalForegroundDepth();
    private static ByteBufferBuilder bodyVertices;
    private static boolean collecting, ready;
    private static ScopeStencilRenderer.Target pendingLens;
    private static float pendingOpacity;
    private record Body(MeshData mesh, ResourceLocation texture, Matrix4f view, Matrix4f projection) {}
    private static final ArrayList<Body> pendingBodies = new ArrayList<>();

    private ThermalSightRenderer() {}

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        var stage = event.getStage();
        if (stage != RenderLevelStageEvent.Stage.AFTER_SKY && stage != RenderLevelStageEvent.Stage.AFTER_ENTITIES
                && stage != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        if (IrisCompat.isRenderingShadowPass()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            ready = false;
            pendingLens = null;
            foreground.resetFrame();
            clearPendingBodies();
            collecting = mc.player != null && mc.screen == null && mc.options.getCameraType().isFirstPerson()
                    && GunWeaponStatus.INSTANCE.thermalSightActive() && GwoShaders.thermalLens() != null
                    && GwoShaders.thermalMask() != null && main.width > 0 && main.height > 0;
            if (!collecting) return;
            int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            try {
                if (bodies == null || bodies.width != main.width || bodies.height != main.height
                        || scene.isStencilEnabled() != main.isStencilEnabled()) {
                    releaseTargets();
                    bodies = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
                    scene = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
                    if (main.isStencilEnabled()) scene.enableStencil();
                    bodies.setClearColor(0, 0, 0, 0);
                }
                bodies.clear(Minecraft.ON_OSX);
            } finally {
                restoreTargets(read, draw);
            }
        } else if (collecting && stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            if (IrisCompat.isShaderPackInUse()) {
                // Iris draws its hand within the world pipeline. Save the world's depth
                // while it still represents terrain and entities at world projection.
                copyScene(main, GL11.GL_DEPTH_BUFFER_BIT);
                ready = true;
            }
        } else if (collecting && stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            collecting = false;
            if (!IrisCompat.isShaderPackInUse()) {
                copyScene(main, GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
                ready = true;
            }
        }
    }

    private static void copyScene(RenderTarget main, int buffers) {
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, scene.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, scene.width, scene.height,
                    buffers, GL11.GL_NEAREST);
        } finally {
            restoreTargets(read, draw);
        }
    }

    public static boolean collecting() {
        return collecting && !IrisCompat.isRenderingShadowPass();
    }

    public static <T extends LivingEntity> void captureBody(T entity, EntityModel<T> model,
                                                           ResourceLocation texture, PoseStack pose) {
        if (!entity.isAlive() || entity.isInvisible() || entity.isSpectator()
                || entity instanceof ArmorStand || entity == Minecraft.getInstance().getCameraEntity()) return;
        if (bodyVertices == null) bodyVertices = new ByteBufferBuilder(65536);
        var buffer = new BufferBuilder(bodyVertices, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
        model.renderToBuffer(pose, buffer, 0, 0, -1);
        var mesh = buffer.build();
        if (mesh == null) return;
        if (IrisCompat.isShaderPackInUse()) {
            // Animated model instances are reused between entities. Keep their posed vertices
            // and camera matrices until the shader pack has finished its world passes.
            pendingBodies.add(new Body(mesh, texture, new Matrix4f(RenderSystem.getModelViewMatrix()),
                    new Matrix4f(RenderSystem.getProjectionMatrix())));
            return;
        }
        drawBodyMask(() -> {
            RenderSystem.setShaderTexture(0, texture);
            BufferUploader.drawWithShader(mesh);
        });
    }

    private static void clearPendingBodies() {
        for (var body : pendingBodies) body.mesh().close();
        pendingBodies.clear();
    }

    private static void drawBodyMask(Runnable submit) {
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), writeDepth = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        ShaderInstance previous = RenderSystem.getShader();
        int texture0 = RenderSystem.getShaderTexture(0);
        try {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, bodies.frameBufferId);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.setShader(GwoShaders::thermalMask);
            submit.run();
        } finally {
            RenderSystem.setShader(() -> previous);
            RenderSystem.setShaderTexture(0, texture0);
            RenderSystem.depthMask(writeDepth);
            RenderSystem.depthFunc(depthFunc);
            if (!depth) RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull();
            if (blend) RenderSystem.enableBlend();
            restoreTargets(read, draw);
        }
    }

    private static void drawQueuedBodies() {
        var shader = GwoShaders.thermalMask();
        for (var body : pendingBodies) {
            RenderSystem.setShaderTexture(0, body.texture());
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS, body.view(), body.projection(),
                    Minecraft.getInstance().getWindow());
            shader.apply();
            try {
                BufferUploader.draw(body.mesh());
            } finally {
                shader.clear();
            }
        }
    }

    public static void renderLens(GltfModelCache.BakedGltfModel model, String stencilNode,
                                  GunRenderContext context, float opacity) {
        if ((!ready && !collecting) || GwoShaders.thermalLens() == null || IrisCompat.isRenderingShadowPass()) return;
        var view = new org.joml.Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.poseStack().last().pose());
        var projection = RenderSystem.getProjectionMatrix();
        var target = model.hasNativePose()
                ? ScopeStencilRenderer.nativeTarget(model, stencilNode, view, projection, false)
                : new ScopeStencilRenderer.Target(ScopeStencilRenderer.projectVertices(model, stencilNode, view, projection), false);
        if (IrisCompat.isShaderPackInUse()) {
            pendingLens = target;
            pendingOpacity = opacity;
            foreground.begin(target);
            return;
        }
        IrisCompat.flush(context.buffers());
        drawLens(target, opacity, false);
    }

    public static void afterOpaqueWeapon() {
        if (pendingLens != null) foreground.finish();
    }

    public static void compositeAfterShaders() {
        var target = pendingLens;
        pendingLens = null;
        if (target == null || !ready || !foreground.ready()) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !mc.options.getCameraType().isFirstPerson()
                || !GunWeaponStatus.INSTANCE.thermalSightActive()) return;
        var main = mc.getMainRenderTarget();
        if (main.width != scene.width || main.height != scene.height) return;
        // The Iris final pass has now resolved color grading, lighting and the hand.
        // Read into a separate texture before masking and writing the finished image.
        copyScene(main, GL11.GL_COLOR_BUFFER_BIT);
        if (!pendingBodies.isEmpty()) {
            try {
                drawBodyMask(ThermalSightRenderer::drawQueuedBodies);
            } finally {
                clearPendingBodies();
            }
        }
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.frameBufferId);
            drawLens(target, pendingOpacity, true);
        } finally {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        }
    }

    private static void drawLens(ScopeStencilRenderer.Target target, float opacity, boolean late) {
        var pass = ScopeStencilRenderer.begin(target, true);
        if (pass == null) return;
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        ShaderInstance previous = RenderSystem.getShader();
        int[] textures = new int[6];
        for (int i = 0; i < textures.length; i++) textures[i] = RenderSystem.getShaderTexture(i);
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            composite(opacity, late);
        } finally {
            for (int i = 0; i < textures.length; i++) RenderSystem.setShaderTexture(i, textures[i]);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.setShader(() -> previous);
            if (!blend) RenderSystem.disableBlend();
            ScopeStencilRenderer.end(pass);
        }
    }

    private static void composite(float opacity, boolean late) {
        RenderSystem.setShader(GwoShaders::thermalLens);
        RenderSystem.setShaderTexture(0, scene.getColorTextureId());
        RenderSystem.setShaderTexture(1, scene.getDepthTextureId());
        RenderSystem.setShaderTexture(2, bodies.getColorTextureId());
        RenderSystem.setShaderTexture(3, bodies.getDepthTextureId());
        foreground.bind(GwoShaders.thermalLens(), late, scene.getDepthTextureId());
        RenderSystem.setShaderColor(1, 1, 1, opacity);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.addVertex(-1, -1, 0).setUv(0, 0);
        quad.addVertex(1, -1, 0).setUv(1, 0);
        quad.addVertex(1, 1, 0).setUv(1, 1);
        quad.addVertex(-1, 1, 0).setUv(0, 1);
        BufferUploader.drawWithShader(quad.buildOrThrow());
    }

    private static void restoreTargets(int read, int draw) {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
    }

    private static void releaseTargets() {
        foreground.close();
        if (bodies != null) bodies.destroyBuffers();
        if (scene != null) scene.destroyBuffers();
        bodies = null;
        scene = null;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ready = false;
        collecting = false;
        pendingLens = null;
        clearPendingBodies();
        releaseTargets();
        if (bodyVertices != null) bodyVertices.close();
        bodyVertices = null;
    }
}
