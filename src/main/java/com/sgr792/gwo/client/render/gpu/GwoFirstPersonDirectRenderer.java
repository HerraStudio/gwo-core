package com.sgr792.gwo.client.render.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.sgr792.gwo.client.camera.GunWeaponStatus;
import com.sgr792.gwo.client.model.bone.BoneMeshModel;
import com.sgr792.gwo.client.render.GwoRenderPass;
import com.sgr792.gwo.client.render.IrisExtendRT;
import com.sgr792.gwo.client.render.direct.CompiledWeaponScene;
import com.sgr792.gwo.client.render.direct.DirectRendererGuard;
import com.sgr792.gwo.client.render.direct.FirstPersonFrameData;
import com.sgr792.gwo.compat.IrisCompat;
import com.sgr792.gwo.mixin.VertexBufferAccessor;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;

/**
 * Direct first-person compatibility submitter. It never creates a RenderCommandQueue and never
 * enters BufferedGltfModelRenderer. State is captured once for the entire weapon pass and changed
 * only when a compiled pipeline/material key changes.
 */
public final class GwoFirstPersonDirectRenderer {
    private static final int UBO_BINDING_POINT = 7;
    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final FloatBuffer BONE_BUFFER = BufferUtils.createFloatBuffer(
            DirectGpuMeshCache.MAX_BONES * DirectGpuMeshCache.UBO_FLOATS_PER_BONE);
    private static final IntBuffer ARM_COUNTS = BufferUtils.createIntBuffer(DirectGpuMeshCache.MAX_BONES);
    private static final PointerBuffer ARM_OFFSETS = BufferUtils.createPointerBuffer(DirectGpuMeshCache.MAX_BONES);
    private static final FloatBuffer ROOT_BUFFER = BufferUtils.createFloatBuffer(16);
    private static final Matrix4f TRANSFORM = new Matrix4f();
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final Matrix3f LOCAL_NORMAL = new Matrix3f();
    private static final Matrix3f NORMAL = new Matrix3f();
    private static final Map<Integer, Map<String, Integer>> UNIFORM_LOCATIONS = new HashMap<>();
    private static int uniformBlockShader = -1;
    private static int transformOverrideShader = -1;
    private static int transformOverrideLocation = -2;
    private static int paletteUbo = -1;
    private static final PaletteUploadDiff PALETTE_DIFF = new PaletteUploadDiff(
            DirectGpuMeshCache.MAX_BONES * DirectGpuMeshCache.UBO_FLOATS_PER_BONE);
    private static Object uploadedFrame;
    private static long uploadedFrameSerial = Long.MIN_VALUE;

    private GwoFirstPersonDirectRenderer() {
    }

    public static boolean supportsScene(CompiledWeaponScene scene) {
        return DirectGpuMeshCache.supported(scene);
    }

    public static boolean available(CompiledWeaponScene scene) {
        return GwoShaders.ready() && supportsScene(scene);
    }

    public static boolean available(FirstPersonFrameData frame) {
        if (frame == null || !available(frame.scene())) return false;
        FirstPersonFrameData.ArmFrameData arms = frame.arms();
        if (arms.present() && arms.nativeOwner() == null && !DirectGpuMeshCache.supported(arms.modularModel())) return false;
        int segments = frame.scene().javaSegments();
        if (arms.present() && arms.nativeOwner() == null) segments += arms.model().boneMeshModel().renderableSegments().size();
        for (FirstPersonFrameData.CartridgeFrameData cartridge : frame.cartridges()) {
            if (cartridge.present() && !cartridge.batch().nativeBacked()) segments += cartridge.count();
        }
        return segments <= DirectGpuMeshCache.MAX_BONES;
    }

    public static DirectFrameScope beginFrame(FirstPersonFrameData frame) {
        if (!available(frame) || !ensureUnifiedPalette(frame)) return null;
        DirectGpuMeshCache.GpuScene scene = DirectGpuMeshCache.get(frame.scene());
        return scene == null ? null : new DirectFrameScope(frame, scene);
    }

    /** One state capture shared by every uninterrupted DIRECT interval in a weapon frame. */
    public static final class DirectFrameScope implements AutoCloseable {
        private final FirstPersonFrameData frame;
        private final DirectGpuMeshCache.GpuScene scene;
        private DirectRendererGuard.PassScope guard;
        private PassState pass;
        private boolean closed;

        private DirectFrameScope(FirstPersonFrameData frame, DirectGpuMeshCache.GpuScene scene) {
            this.frame = frame;
            this.scene = scene;
        }

        public boolean renderOpaque() {
            PassState state = state();
            if (state == null) return false;
            drawSceneBatches(frame, scene, scene.opaqueBatches(), state);
            drawArms(frame, state);
            drawCartridges(frame, state);
            return true;
        }

        public boolean renderTransparent() {

            if (scene.transparentBatches().length == 0) return !closed;
            PassState state = state();
            if (state == null) return false;
            drawSceneBatches(frame, scene, scene.transparentBatches(), state);
            return true;

    }

        public boolean renderSpecial(CompiledWeaponScene.SpecialKind kind,
                                     int modelIndex,
                                     GltfRenderMaterial material) {
            if (kind == null || material == null || modelIndex < 0
                    || modelIndex >= frame.scene().models().length) return false;
            boolean nativeModel = frame.scene().models()[modelIndex].model().hasNativePose();
            material = PbrBindingPolicy.route(material, IrisCompat.isShaderPackInUse());
            PassState state = state();
            if (state == null) return false;
            ShaderInstance shader = GltfShaderResolver.resolve(
                    material, GwoRenderPass.FIRST_PERSON,
                    IrisCompat.isShaderPackInUse());
            if (shader == null || !ensureUniformBlock(shader)) return false;
            state.applyPipeline(CompiledWeaponScene.RasterStateKey.of(material));
            state.applyShader(shader, nativeModel ? null : scene.vertexBuffer(), frame.weaponRootMatrix());
            state.applyMaterial(Integer.MIN_VALUE + kind.ordinal(), shader, material, 1.0F,
                    false, false);
            state.applyBoneBase(shader, 0);
            if (nativeModel) {
                var pose = frame.nativePose(modelIndex);
                NativeModelDraw.get(frame.scene().models()[modelIndex].model()).drawSurfaces(
                        pose.pose().get(), frame.modelRootMatrix(modelIndex), frame.packedLight(),
                        (bone, mesh) -> frame.scene().matchesSpecialSurface(kind, modelIndex, bone, mesh),
                        pose.visible());
                return true;
            }
            if (scene.separate()) drawSeparateSegments(frame, scene,
                    scene.specialSegmentIndices(modelIndex, kind), state, shader);
            else drawSceneSpecialRanges(frame, scene, modelIndex, kind);
            return true;
        }

        /** End the current interval before an Iris/FBO/stencil/external-render ownership change. */
        public void barrier() {
            if (closed || pass == null) return;
            closeInterval();
        }

        private PassState state() {
            if (closed) return null;
            if (pass == null) {
                guard = DirectRendererGuard.beginPass();
                pass = PassState.begin();
                GL31.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, UBO_BINDING_POINT, paletteUbo);
            }
            return pass;
        }

        private void closeInterval() {

            if (pass != null) {
                pass.close();
                pass = null;
            }
            if (guard != null) {
                guard.close();
                guard = null;
            }

        }

        @Override
        public void close() {
            if (closed) return;
            closeInterval();
            closed = true;
        }
    }

    private static void drawSceneSpecialRanges(FirstPersonFrameData frame,
                                               DirectGpuMeshCache.GpuScene scene,
                                               int modelIndex,
                                               CompiledWeaponScene.SpecialKind kind) {
        VertexBufferAccessor accessor = (VertexBufferAccessor) scene.vertexBuffer();
        int rangeStart = -1;
        int rangeCount = 0;
        for (int segmentIndex : scene.specialSegmentIndices(modelIndex, kind)) {
            DirectGpuMeshCache.SceneSegment segment = scene.segments()[segmentIndex];
            boolean visible = frame.visible(segment.globalBoneSlot());
            if (!visible) {
                if (rangeStart >= 0) drawElements(accessor, rangeCount, rangeStart);
                rangeStart = -1;
                rangeCount = 0;
            } else if (rangeStart >= 0 && segment.vertexStart() == rangeStart + rangeCount) {
                rangeCount += segment.vertexCount();
            } else {
                if (rangeStart >= 0) drawElements(accessor, rangeCount, rangeStart);
                rangeStart = segment.vertexStart();
                rangeCount = segment.vertexCount();
            }
        }
        if (rangeStart >= 0) drawElements(accessor, rangeCount, rangeStart);
    }

    /** Protected FX bind poses stay in native memory; this remains inside the DIRECT backend. */
    public static boolean renderDetachedNativeModel(com.sgr792.gwo.client.GltfModelCache.BakedGltfModel model,
            GltfRenderMaterial material, Matrix4f root, int packedLight) {
        return renderDetachedNativeModel(model,material,root,packedLight,null);
    }
    public static boolean renderDetachedNativeModel(com.sgr792.gwo.client.GltfModelCache.BakedGltfModel model,
            GltfRenderMaterial material, Matrix4f root, int packedLight, String localBone) {
        if (model == null || !model.hasNativePose() || material == null || material.diffuse() == null
                || root == null || !GwoShaders.ready()) return false;
        material = PbrBindingPolicy.route(material, IrisCompat.isShaderPackInUse());
        ShaderInstance shader = GltfShaderResolver.resolve(material, GwoRenderPass.FIRST_PERSON,
                IrisCompat.isShaderPackInUse());
        if (shader == null || !ensureUniformBlock(shader)) return false;
        NativeModelDraw draw = NativeModelDraw.get(model);
        if (!draw.hasGeometry() || localBone != null && !draw.hasPart(localBone)) return false;
        try (DirectRendererGuard.PassScope ignored = DirectRendererGuard.beginPass();
             PassState pass = PassState.begin()) {
            pass.applyPipeline(CompiledWeaponScene.RasterStateKey.of(material));
            // The native palette includes the supplied root exactly once.
            pass.applyShader(shader, null, new Matrix4f());
            pass.applyMaterial(Integer.MIN_VALUE + 96, shader, material, 1, false, false);
            setInt(shader, "GwoEnvironmentLightOnly", 1);
            pass.applyBoneBase(shader, 0);
            if(localBone==null)draw.drawRest(root,packedLight);else draw.drawRestPart(root,packedLight,localBone);
            return true;
        } finally {
            uploadedFrame = null;
            uploadedFrameSerial = Long.MIN_VALUE;
        }
    }

    /** Draws detached first-person FX geometry without re-entering the legacy GLB submitter. */
    public static boolean renderDetachedModel(Object owner,
                                              BoneMeshModel model,
                                              GltfRenderMaterial material,
                                              Matrix4f root,
                                              Function<String, Matrix4f> matrixProvider,
                                              int packedLight) {
        return drawDetached(owner, model, material, root, null, 1, matrixProvider, packedLight);
    }

    /** Draw identical FX models in order, keeping their shader, palette, material and lightmap bound. */
    public static boolean renderDetachedModels(Object owner, BoneMeshModel model, GltfRenderMaterial material,
                                               Matrix4f[] roots, int count, Function<String, Matrix4f> matrixProvider,
                                               int packedLight) {
        if (roots == null || count < 1 || count > roots.length) return false;
        return drawDetached(owner, model, material, roots[0], roots, count, matrixProvider, packedLight);
    }

    private static boolean drawDetached(Object owner, BoneMeshModel model, GltfRenderMaterial material,
                                        Matrix4f root, Matrix4f[] roots, int count,
                                        Function<String, Matrix4f> matrixProvider, int packedLight) {
        if (owner == null || model == null || model.isEmpty() || material == null
                || !GwoShaders.ready() || model.renderableSegments().size() > DirectGpuMeshCache.MAX_BONES) {
            return false;
        }
        material = PbrBindingPolicy.route(material, IrisCompat.isShaderPackInUse());
        DirectGpuMeshCache.GpuMesh mesh = DirectGpuMeshCache.get(owner, model);
        if (mesh == null || mesh.segments().length == 0) return false;
        ShaderInstance shader = GltfShaderResolver.resolve(
                material, GwoRenderPass.FIRST_PERSON,
                IrisCompat.isShaderPackInUse());
        if (shader == null || !ensureUniformBlock(shader)) return false;

        boolean instanced = count > 1 && count <= DirectGpuMeshCache.MAX_BONES && mesh.segments().length == 1
                && !IrisCompat.isShaderPackInUse() && uniformLocation(shader.getId(), "GwoUseInstanceBoneSlot") >= 0;
        BONE_BUFFER.clear();
        if (instanced) {
            Matrix4f local = matrixProvider == null ? null : matrixProvider.apply(mesh.segments()[0].boneName());
            if (local == null) local = IDENTITY;
            LOCAL_NORMAL.set(local).normal();
            for (int i = 0; i < count; i++) {
                roots[i].mul(local, TRANSFORM);
                // The original shader applies the root's linear part after the local normal matrix.
                NORMAL.set(roots[i]).mul(LOCAL_NORMAL);
                putPaletteEntry(TRANSFORM, NORMAL, true, packedLight);
            }
        } else {
            for (DirectGpuMeshCache.Segment segment : mesh.segments()) {
                Matrix4f local = matrixProvider == null ? null : matrixProvider.apply(segment.boneName());
                TRANSFORM.identity();
                if (local != null) TRANSFORM.set(local);
                putPaletteEntry(TRANSFORM, true, packedLight);
            }
        }
        BONE_BUFFER.flip();
        uploadPaletteBuffer(instanced ? count : mesh.segments().length);
        // This palette is FX-owned; never allow the next weapon pass to reuse it as frame data.
        uploadedFrame = null;
        uploadedFrameSerial = Long.MIN_VALUE;

        // FX can run after a RenderType has disabled the light layer (texture slot 2 = 0).
        // packedLight alone is insufficient: setDefaultUniforms snapshots the texture binding.
        boolean ownLightLayer = !IrisCompat.isShaderPackInUse();
        int previousLightTexture = RenderSystem.getShaderTexture(2);
        int previousActiveTexture = GlStateManager._getActiveTexture();
        try (DirectRendererGuard.PassScope ignored = DirectRendererGuard.beginPass();
             PassState pass = PassState.begin()) {
            if (ownLightLayer) Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
            pass.applyPipeline(CompiledWeaponScene.RasterStateKey.of(material));
            pass.applyShader(shader, mesh.vertexBuffer(), instanced || root == null ? IDENTITY : root);
            pass.applyMaterial(Integer.MIN_VALUE + 96, shader, material, 1.0F,
                    false, false);
            setInt(shader, "GwoEnvironmentLightOnly", 1);
            pass.applyBoneBase(shader, 0);
            GL31.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, UBO_BINDING_POINT, paletteUbo);
            VertexBufferAccessor buffer = (VertexBufferAccessor) mesh.vertexBuffer();
            if (instanced) {
                pass.applyInstanceBoneSlot(shader, true);
                drawInstances(buffer, mesh.segments()[0], count);
                return true;
            }
            drawElements(buffer, mesh.vertexCount(), 0);
            for (int i = 1; i < count; i++) {
                setWeaponRoot(shader, roots[i], true);
                drawElements(buffer, mesh.vertexCount(), 0);
            }
            return true;
        } finally {
            if (ownLightLayer) {
                RenderSystem.setShaderTexture(2, previousLightTexture);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 2);
                GlStateManager._bindTexture(previousLightTexture);
                GlStateManager._activeTexture(previousActiveTexture);
            }
        }
    }

    private static void drawArms(FirstPersonFrameData frame, PassState pass) {
        FirstPersonFrameData.ArmFrameData arms = frame.arms();
        if (!arms.present()) return;
        if (arms.nativeOwner() != null) {
            GltfRenderMaterial material = PbrBindingPolicy.route(arms.material(), IrisCompat.isShaderPackInUse());
            ShaderInstance shader = GltfShaderResolver.resolve(material, GwoRenderPass.FIRST_PERSON, IrisCompat.isShaderPackInUse());
            if (shader == null || !ensureUniformBlock(shader)) return;
            pass.applyPipeline(CompiledWeaponScene.RasterStateKey.of(material));
            pass.applyShader(shader, null, frame.weaponRootMatrix());
            pass.applyMaterial(Integer.MIN_VALUE, shader, material, 1.0F, false, false);
            NativeModelDraw.get(arms.model()).drawArms(arms.nativeOwner(), new Matrix4f(), frame.packedLight(), arms.slim());
            return;
        }
        DirectGpuMeshCache.GpuMesh mesh = DirectGpuMeshCache.get(arms.modularModel());
        if (mesh == null) return;
        GltfRenderMaterial material = PbrBindingPolicy.route(
                arms.material(), IrisCompat.isShaderPackInUse());
        ShaderInstance shader = GltfShaderResolver.resolve(
                material, GwoRenderPass.FIRST_PERSON,
                IrisCompat.isShaderPackInUse());
        if (shader == null || !ensureUniformBlock(shader)) return;
        pass.applyPipeline(CompiledWeaponScene.RasterStateKey.of(material));
        pass.applyShader(shader, mesh.vertexBuffer(), frame.weaponRootMatrix());
        pass.applyMaterial(Integer.MIN_VALUE, shader, material, 1.0F, false, false);
        pass.applyBoneBase(shader, arms.paletteBase());
        drawArmRanges(arms, mesh);

    }

    private static void drawArmRanges(FirstPersonFrameData.ArmFrameData arms,
                                      DirectGpuMeshCache.GpuMesh mesh) {
        if (mesh.nativeBacked()) {
            for (var segment : mesh.segments()) {
                if (arms.visible(segment.localBone())) mesh.drawNative(segment.shaderSlot());
            }
            return;
        }
        VertexBufferAccessor accessor = (VertexBufferAccessor) mesh.vertexBuffer();
        ARM_COUNTS.clear();
        ARM_OFFSETS.clear();
        int rangeStart = -1;
        int rangeCount = 0;
        for (DirectGpuMeshCache.Segment segment : mesh.segments()) {
            if (!arms.visible(segment.localBone())) {
                appendMultiRange(accessor, ARM_COUNTS, ARM_OFFSETS, rangeStart, rangeCount);
                rangeStart = -1;
                rangeCount = 0;
                continue;
            }
            if (rangeStart >= 0 && segment.vertexStart() == rangeStart + rangeCount) {
                rangeCount += segment.vertexCount();
            } else {
                appendMultiRange(accessor, ARM_COUNTS, ARM_OFFSETS, rangeStart, rangeCount);
                rangeStart = segment.vertexStart();
                rangeCount = segment.vertexCount();
            }
        }
        appendMultiRange(accessor, ARM_COUNTS, ARM_OFFSETS, rangeStart, rangeCount);
        ARM_COUNTS.flip();
        ARM_OFFSETS.flip();
        submitMultiRanges(accessor, ARM_COUNTS, ARM_OFFSETS);
    }

    private static void drawCartridges(FirstPersonFrameData frame, PassState pass) {
        int materialIndex = Integer.MIN_VALUE + 64;
        for (FirstPersonFrameData.CartridgeFrameData cartridge : frame.cartridges()) {
            if (!cartridge.present()) continue;
            if (cartridge.batch().nativeBacked()) {
                GltfRenderMaterial material = PbrBindingPolicy.route(cartridge.batch().directMaterial(), IrisCompat.isShaderPackInUse());
                ShaderInstance shader = GltfShaderResolver.resolve(material,GwoRenderPass.FIRST_PERSON,IrisCompat.isShaderPackInUse());
                if (shader == null || !ensureUniformBlock(shader)) continue;
                NativeModelDraw draw = NativeModelDraw.get(cartridge.batch().nativeModel());
                pass.applyPipeline(CompiledWeaponScene.RasterStateKey.of(material));
                pass.applyShader(shader,null,frame.weaponRootMatrix());
                pass.applyMaterial(materialIndex++,shader,material,1,false,false);
                pass.applyInstanceBoneSlot(shader,false);
                pass.applyBoneBase(shader,0);
                for (int i=0;i<cartridge.count();i++) {
                    Matrix4f root = cartridge.transform(i);
                    if (root != null) draw.drawRest(root,frame.packedLight());
                }
                continue;
            }
            DirectGpuMeshCache.GpuMesh mesh = DirectGpuMeshCache.get(
                    cartridge.batch(), cartridge.batch().directBoneMesh());
            if (mesh == null) continue;
            GltfRenderMaterial material = PbrBindingPolicy.route(
                    cartridge.batch().directMaterial(), IrisCompat.isShaderPackInUse());
            ShaderInstance shader = GltfShaderResolver.resolve(
                    material, GwoRenderPass.FIRST_PERSON,
                    IrisCompat.isShaderPackInUse());
            if (shader == null || !ensureUniformBlock(shader)) continue;
            pass.applyPipeline(CompiledWeaponScene.RasterStateKey.of(material));
            pass.applyShader(shader, mesh.vertexBuffer(), frame.weaponRootMatrix());
            pass.applyMaterial(materialIndex++, shader, material, 1.0F, false, false);
            pass.applyBoneBase(shader, cartridge.paletteBase());
            pass.applyInstanceBoneSlot(shader, true);
            drawCartridgeInstances(cartridge, mesh);
            pass.applyInstanceBoneSlot(shader, false);

        }
    }

    private static void drawCartridgeInstances(FirstPersonFrameData.CartridgeFrameData cartridge,
                                               DirectGpuMeshCache.GpuMesh mesh) {
        if (cartridge.count() <= 0 || mesh.segments().length == 0) return;
        drawInstances((VertexBufferAccessor) mesh.vertexBuffer(), mesh.segments()[0], cartridge.count());
    }

    private static void drawInstances(VertexBufferAccessor accessor, DirectGpuMeshCache.Segment segment, int count) {
        VertexFormat.IndexType type = accessor.gwo$getIndexType();
        GL31.glDrawElementsInstanced(accessor.gwo$getMode().asGLMode, segment.vertexCount(),
                type.asGLType, (long) segment.vertexStart() * type.bytes, count);

    }

    public static void clearOnRenderThread() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(GwoFirstPersonDirectRenderer::clearOnRenderThread);
            return;
        }
        DirectGpuMeshCache.clear();
        WeightedGltfMeshRenderer.clear();
        com.sgr792.gwo.client.GltfGunRenderer.clearScopeStencilAttachmentsOnRenderThread();
        clearShaderBindings();
        GltfMaterialUniformUploader.clear();
        uploadedFrame = null;
        uploadedFrameSerial = Long.MIN_VALUE;
        PALETTE_DIFF.clear();
        if (paletteUbo != -1) {
            GL15.glDeleteBuffers(paletteUbo);
            paletteUbo = -1;
        }
    }

    static void clearShaderBindings() {
        UNIFORM_LOCATIONS.clear();
        uniformBlockShader = -1;
        transformOverrideShader = -1;
        transformOverrideLocation = -2;
    }

    private static boolean ensureUnifiedPalette(FirstPersonFrameData frame) {

            if (uploadedFrame == frame.cacheIdentity() && uploadedFrameSerial == frame.frameSerial() && paletteUbo != -1) {
                return true;
            }
            BONE_BUFFER.clear();
            DirectGpuMeshCache.GpuScene gpuScene = DirectGpuMeshCache.get(frame.scene());
            if (gpuScene == null) return false;
            int paletteBase = buildCompiledScenePalette(frame, gpuScene);
            if (paletteBase < 0) return false;
            FirstPersonFrameData.ArmFrameData arms = frame.arms();
            if (arms.present() && arms.nativeOwner() == null) {
                DirectGpuMeshCache.GpuMesh mesh = DirectGpuMeshCache.get(arms.modularModel());
                if (mesh == null || paletteBase + mesh.segments().length > DirectGpuMeshCache.MAX_BONES) {
                    return false;
                }
                arms.setPaletteBase(paletteBase);
                for (DirectGpuMeshCache.Segment segment : mesh.segments()) {
                    Matrix4f local = arms.boneMatrix(segment.localBone());
                    TRANSFORM.identity();
                    if (local != null) TRANSFORM.mul(local);
                    putPaletteEntry(TRANSFORM, arms.visible(segment.localBone()), frame.packedLight());
                }
                paletteBase += mesh.segments().length;
            }
            for (FirstPersonFrameData.CartridgeFrameData cartridge : frame.cartridges()) {
                if (!cartridge.present() || cartridge.batch().nativeBacked()) continue;
                DirectGpuMeshCache.GpuMesh mesh = DirectGpuMeshCache.get(
                        cartridge.batch(), cartridge.batch().directBoneMesh());
                int visible = cartridge.count();
                if (mesh == null || visible <= 0
                        || paletteBase + visible > DirectGpuMeshCache.MAX_BONES) {
                    return false;
                }
                cartridge.setPaletteBase(paletteBase);
                for (int i = 0; i < visible; i++) {
                    Matrix4f transform = cartridge.transform(i);
                    TRANSFORM.identity();
                    if (transform != null) TRANSFORM.set(transform);
                    putPaletteEntry(TRANSFORM, transform != null, frame.packedLight());
                }
                paletteBase += visible;
            }
            BONE_BUFFER.flip();
            uploadPaletteBuffer(paletteBase);
            uploadedFrame = frame.cacheIdentity();
            uploadedFrameSerial = frame.frameSerial();
            return true;

    }

    private static int buildCompiledScenePalette(FirstPersonFrameData frame,
                                                  DirectGpuMeshCache.GpuScene scene) {
        int paletteEntries = scene.scenePaletteEntryCount();
        if (paletteEntries < 0 || paletteEntries > DirectGpuMeshCache.MAX_BONES
                || scene.segments().length != paletteEntries) {
            return -1;
        }
        for (CompiledWeaponScene.ModelDescriptor model : frame.scene().models()) {
            int paletteBase = scene.modelPaletteBase(model.index());
            if (model.model().hasNativePose()) { frame.nativePose(model.index()); continue; }
            if (paletteBase < 0) return -1;
            frame.setModelPaletteBase(model.index(), paletteBase);
        }
        for (DirectGpuMeshCache.SceneSegment segment : scene.segments()) {
            Matrix4f modelRoot = frame.modelRootMatrix(segment.modelIndex());
            Matrix4f local = frame.localBoneMatrix(segment.globalBoneSlot());
            TRANSFORM.identity();
            if (modelRoot != null) TRANSFORM.mul(modelRoot);
            if (local != null) TRANSFORM.mul(local);
            putPaletteEntry(TRANSFORM, frame.visible(segment.globalBoneSlot()), frame.packedLight());
        }
        return paletteEntries;
    }

    private static void uploadPaletteBuffer(int paletteEntries) {

        int first = PALETTE_DIFF.update(BONE_BUFFER);
        if (first < 0 && paletteUbo != -1) return;
        if (paletteUbo == -1) {
            paletteUbo = GL15.glGenBuffers();
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, paletteUbo);
            GL15.glBufferData(GL31.GL_UNIFORM_BUFFER,
                    (long) DirectGpuMeshCache.MAX_BONES * DirectGpuMeshCache.UBO_FLOATS_PER_BONE
                            * Float.BYTES, GL15.GL_DYNAMIC_DRAW);
        } else {
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, paletteUbo);
        }
        if (first < 0) {
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
            return;
        }
        int previousPosition = BONE_BUFFER.position();
        int previousLimit = BONE_BUFFER.limit();
        int end = PALETTE_DIFF.end();
        try {
            BONE_BUFFER.limit(end).position(first);
            GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER, (long) first * Float.BYTES, BONE_BUFFER);
        } finally {
            BONE_BUFFER.limit(previousLimit).position(previousPosition);
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
        }

    }

    private static void putPaletteEntry(Matrix4f transform, boolean visible, int packedLight) {
        putPaletteEntry(transform, NORMAL.set(transform).normal(), visible, packedLight);
    }

    private static void putPaletteEntry(Matrix4f transform, Matrix3f normal, boolean visible, int packedLight) {
        BonePaletteWriter.putMatrix(BONE_BUFFER, transform);
        putMat3(normal);
        BONE_BUFFER.put((float) (packedLight & 0xFFFF));
        BONE_BUFFER.put((float) ((packedLight >> 16) & 0xFFFF));
        BONE_BUFFER.put(visible ? 1.0F : 0.0F).put(0.0F);
    }

    private static void drawSceneBatches(FirstPersonFrameData frame,
                                         DirectGpuMeshCache.GpuScene scene,
                                         DirectGpuMeshCache.SceneBatch[] batches,
                                         PassState pass) {
        for (DirectGpuMeshCache.SceneBatch batch : batches) {
            float alphaMultiplier = batch.pass() == CompiledWeaponScene.DrawPass.TRANSPARENT
                    ? frame.transparentAlpha(batch.alphaDrawIndex()) : 1.0F;
            if (!TransparencyPolicy.isVisible(alphaMultiplier)) continue;
            if (batch.materialIndex() < 0 || batch.materialIndex() >= frame.scene().materials().length) continue;
            int visible = scene.separate() ? countVisibleSegments(frame, scene, batch.segmentIndices())
                    : prepareSceneRanges(frame, scene, batch);
            if (visible == 0 && batch.nativeDrawIndices().length == 0) continue;
            CompiledWeaponScene.MaterialDescriptor descriptor = frame.scene().materials()[batch.materialIndex()];
            GltfRenderMaterial material = descriptor.routed(IrisCompat.isShaderPackInUse());
            ShaderInstance shader = GltfShaderResolver.resolve(
                    material, GwoRenderPass.FIRST_PERSON,
                    IrisCompat.isShaderPackInUse());
            if (shader == null || !ensureUniformBlock(shader)) continue;
            pass.applyPipeline(descriptor.rasterState());
            pass.applyShader(shader, scene.vertexBuffer(), frame.weaponRootMatrix());
            pass.applyMaterial(batch.materialIndex(), shader, material, alphaMultiplier,
                    neutralTransparentPbr(frame.scene(), batch),
                    opticalTransparentPbr(frame.scene(), batch));
            pass.applyBoneBase(shader, 0);
            if (visible > 0) {
                if (scene.separate()) drawSeparateSegments(frame, scene, batch.segmentIndices(), pass, shader);
                else submitMultiRanges((VertexBufferAccessor) scene.vertexBuffer(), batch.counts(), batch.offsets());
            }
            var descriptors = batch.pass() == CompiledWeaponScene.DrawPass.OPAQUE
                    ? frame.scene().opaqueDraws() : frame.scene().transparentDraws();
            for (int index : batch.nativeDrawIndices()) {
                var draw = descriptors[index];
                var model = frame.scene().models()[draw.modelIndex()];
                var pose = frame.nativePose(draw.modelIndex());
                pass.applyShader(shader, null, frame.weaponRootMatrix());
                pass.applyBoneBase(shader, 0);
                NativeModelDraw.get(model.model()).draw(pose.pose().get(), frame.modelRootMatrix(model.index()),
                        frame.packedLight(), (bone, mesh) -> draw.matchedMeshNames().contains(mesh)
                                && pose.visible().test(bone, mesh));
            }

        }
    }

    private static int countVisibleSegments(FirstPersonFrameData frame,
                                            DirectGpuMeshCache.GpuScene scene, int[] indices) {
        int count = 0;
        for (int index : indices) if (frame.visible(scene.segments()[index].globalBoneSlot())) count++;
        return count;
    }

    private static void drawSeparateSegments(FirstPersonFrameData frame,
                                             DirectGpuMeshCache.GpuScene scene, int[] indices,
                                             PassState pass, ShaderInstance shader) {
        for (int index : indices) {
            var segment = scene.segments()[index];
            if (!frame.visible(segment.globalBoneSlot())) continue;
            var mesh = scene.modelMesh(segment.modelIndex());
            int base = scene.modelPaletteBase(segment.modelIndex());
            pass.applyShader(shader, mesh.vertexBuffer(), frame.weaponRootMatrix());
            pass.applyBoneBase(shader, base);
            if (mesh.nativeBacked()) mesh.drawNative(segment.paletteSlot() - base);
            else drawElements((VertexBufferAccessor) mesh.vertexBuffer(), segment.vertexCount(), segment.vertexStart());
        }
    }

    /**
     * Magazine windows and other structural glass can share a weapon atlas whose PBR sidecars
     * describe the opaque metal around them. Optical lenses are authored reflective surfaces and
     * must keep their own PBR holder; replacing it with the neutral pair makes the lens disappear.
     */
    private static boolean neutralTransparentPbr(CompiledWeaponScene scene,
                                                 DirectGpuMeshCache.SceneBatch batch) {
        if (scene == null || batch == null
                || batch.pass() != CompiledWeaponScene.DrawPass.TRANSPARENT) return false;
        int drawIndex = batch.alphaDrawIndex();
        if (drawIndex < 0 || drawIndex >= scene.transparentDraws().length) return false;
        CompiledWeaponScene.DrawDescriptor draw = scene.transparentDraws()[drawIndex];
        return TransparencyPolicy.usesNeutralIrisPbr(true, draw.opticalSurface());
    }

    private static boolean opticalTransparentPbr(CompiledWeaponScene scene,
                                                 DirectGpuMeshCache.SceneBatch batch) {
        if (scene == null || batch == null
                || batch.pass() != CompiledWeaponScene.DrawPass.TRANSPARENT) return false;
        int drawIndex = batch.alphaDrawIndex();
        if (drawIndex < 0 || drawIndex >= scene.transparentDraws().length) return false;
        return TransparencyPolicy.usesOpticalIrisPbr(
                true, scene.transparentDraws()[drawIndex].opticalSurface());
    }

    private static int prepareSceneRanges(FirstPersonFrameData frame,
                                       DirectGpuMeshCache.GpuScene scene,
                                       DirectGpuMeshCache.SceneBatch batch) {
        VertexBufferAccessor accessor = (VertexBufferAccessor) scene.vertexBuffer();
        // Minecraft's shared sequential index buffer can grow from SHORT to INT
        // without replacing this scene or changing bone visibility.
        VertexFormat.IndexType indexType = accessor.gwo$getIndexType();
        if (batch.visibilityOwner() == frame.cacheIdentity()
                && batch.visibilityGeneration() == frame.visibilityGeneration()
                && batch.rangeIndexType() == indexType) {
            return batch.visibleSegments();
        }
        IntBuffer counts = batch.counts();
        PointerBuffer offsets = batch.offsets();
        counts.clear();
        offsets.clear();
        int rangeStart = -1;
        int rangeCount = 0;
        int visible = 0;
        for (int segmentIndex : batch.segmentIndices()) {
            if (segmentIndex < 0 || segmentIndex >= scene.segments().length) continue;
            DirectGpuMeshCache.SceneSegment segment = scene.segments()[segmentIndex];
            if (!frame.visible(segment.globalBoneSlot())) {
                appendMultiRange(accessor, counts, offsets, rangeStart, rangeCount);
                rangeStart = -1;
                rangeCount = 0;
                continue;
            }
            visible++;
            if (rangeStart >= 0 && segment.vertexStart() == rangeStart + rangeCount) {
                rangeCount += segment.vertexCount();
            } else {
                appendMultiRange(accessor, counts, offsets, rangeStart, rangeCount);
                rangeStart = segment.vertexStart();
                rangeCount = segment.vertexCount();
            }
        }
        appendMultiRange(accessor, counts, offsets, rangeStart, rangeCount);
        counts.flip();
        offsets.flip();
        batch.visibilityOwner(frame.cacheIdentity());
        batch.visibilityGeneration(frame.visibilityGeneration());
        batch.visibleSegments(visible);
        batch.rangeIndexType(indexType);
        return visible;
    }

    private static void appendMultiRange(VertexBufferAccessor accessor, IntBuffer counts,
                                         PointerBuffer offsets, int start, int count) {
        if (start < 0 || count <= 0) return;
        VertexFormat.IndexType type = accessor.gwo$getIndexType();
        counts.put(count);
        offsets.put((long) start * type.bytes);
    }

    private static void submitMultiRanges(VertexBufferAccessor accessor, IntBuffer counts,
                                          PointerBuffer offsets) {
        int drawCount = counts.remaining();
        if (drawCount <= 0) return;
        VertexFormat.IndexType type = accessor.gwo$getIndexType();
        if (drawCount == 1) {
            GlStateManager._drawElements(accessor.gwo$getMode().asGLMode, counts.get(0),
                    type.asGLType, offsets.get(0));
        } else {
            GL14.glMultiDrawElements(accessor.gwo$getMode().asGLMode,
                    counts, type.asGLType, offsets);
        }

    }

    private static boolean ensureUniformBlock(ShaderInstance shader) {
        int program = shader.getId();
        if (program == 0) return false;
        if (program == uniformBlockShader) return true;
        int block = GL31.glGetUniformBlockIndex(program, "GwoBoneUBO");
        if (block == GL31.GL_INVALID_INDEX) return false;
        GL31.glUniformBlockBinding(program, block, UBO_BINDING_POINT);
        uniformBlockShader = program;
        return true;
    }

    private static void uploadFrameUniforms(ShaderInstance shader) {
        uploadMuzzleFlash(shader);
    }

    private static void uploadMuzzleFlash(ShaderInstance shader) {
        GunWeaponStatus status = GunWeaponStatus.INSTANCE;
        float intensity = status.muzzleFlashIntensity();
        int intensityLocation = uniformLocation(shader.getId(), "MuzzleFlashIntensity");
        if (intensityLocation < 0) return;
        GL20.glUniform1f(intensityLocation, intensity);
        if (intensity <= 0.0F || status.muzzleFlashPosition() == null) return;
        var position = status.muzzleFlashPosition();
        int positionLocation = uniformLocation(shader.getId(), "MuzzleFlashPosition");
        int radiusLocation = uniformLocation(shader.getId(), "MuzzleFlashRadius");
        if (positionLocation >= 0) GL20.glUniform3f(positionLocation, position.x, position.y, position.z);
        if (radiusLocation >= 0) GL20.glUniform1f(radiusLocation, status.muzzleFlashRadius());
    }

    /**
     * The standalone GWO shader is not managed by Iris, so its auxiliary texture units are also
     * committed to the live OpenGL state. Shader-pack rendering deliberately does not use this
     * helper; Iris must remain the sole owner of its PBR sidecar units.
     */
    private static void bindTextureUnit(int unit, ResourceLocation texture) {
        RenderSystem.setShaderTexture(unit, texture);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(RenderSystem.getShaderTexture(unit));
    }

    private static boolean sameTexture(ResourceLocation first, ResourceLocation second) {
        return first == second || first != null && first.equals(second);
    }

    private static void countTextureBinds(int executed) {

    }

    private static void setTransformOverride(ShaderInstance shader, int value) {
        Uniform uniform = shader.getUniform("GwoDoTransformOverride");
        if (uniform != null) {
            uniform.set(value);
            uniform.upload();
            return;
        }
        int program = shader.getId();
        if (program != transformOverrideShader) {
            transformOverrideShader = program;
            transformOverrideLocation = GL20.glGetUniformLocation(program, "GwoDoTransformOverride");
        }
        if (transformOverrideLocation >= 0) GL20.glUniform1i(transformOverrideLocation, value);
    }

    private static void setWeaponRoot(ShaderInstance shader, Matrix4f root, boolean enabled) {
        setInt(shader, "GwoUseWeaponRoot", enabled ? 1 : 0);
        if (!enabled || root == null) return;
        int location = uniformLocation(shader.getId(), "GwoWeaponRoot");
        if (location < 0) return;
        ROOT_BUFFER.clear();
        root.get(ROOT_BUFFER);
        GL20.glUniformMatrix4fv(location, false, ROOT_BUFFER);
    }

    private static void setInt(ShaderInstance shader, String name, int value) {
        Uniform uniform = shader.getUniform(name);
        if (uniform != null) {
            uniform.set(value);
            uniform.upload();
        } else {
            int location = uniformLocation(shader.getId(), name);
            if (location >= 0) GL20.glUniform1i(location, value);
        }
    }

    private static int uniformLocation(int program, String name) {
        return UNIFORM_LOCATIONS.computeIfAbsent(program, ignored -> new HashMap<>())
                .computeIfAbsent(name, key -> GL20.glGetUniformLocation(program, key));
    }

    private static void drawElements(VertexBufferAccessor accessor, int count, int offset) {
        VertexFormat.IndexType type = accessor.gwo$getIndexType();
        GlStateManager._drawElements(accessor.gwo$getMode().asGLMode, count,
                type.asGLType, (long) offset * type.bytes);

    }

    private static void putMat3(Matrix3f matrix) {
        BONE_BUFFER.put(matrix.m00()).put(matrix.m01()).put(matrix.m02()).put(0);
        BONE_BUFFER.put(matrix.m10()).put(matrix.m11()).put(matrix.m12()).put(0);
        BONE_BUFFER.put(matrix.m20()).put(matrix.m21()).put(matrix.m22()).put(0);
    }

    private static final class PassState implements AutoCloseable {
        private final boolean depthMask;
        private final boolean depthTest;
        private final boolean cull;
        private final boolean blend;
        private final float red;
        private final float green;
        private final float blue;
        private final float alpha;
        private final boolean ownLightLayer;
        private final int previousLightTexture;
        private CompiledWeaponScene.RasterStateKey pipeline;
        private ShaderInstance shader;
        private VertexBuffer vertexBuffer;
        private int materialIndex = -1;
        private float materialAlpha = Float.NaN;
        private boolean materialNeutralPbr;
        private boolean materialOpticalPbr;
        private int boneBase = Integer.MIN_VALUE;
        private boolean instanceBoneSlot;
        private IrisTransparentBlendState.Scope irisBlend;
        private ResourceLocation vanillaUnit0;
        private ResourceLocation vanillaUnit1;
        private ResourceLocation vanillaUnit3;
        private ResourceLocation vanillaUnit4;
        private ResourceLocation vanillaUnit5;
        private ResourceLocation vanillaUnit6;

        private PassState(boolean depthMask, boolean depthTest, boolean cull, boolean blend,
                          float red, float green, float blue, float alpha) {
            this.depthMask = depthMask;
            this.depthTest = depthTest;
            this.cull = cull;
            this.blend = blend;
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.alpha = alpha;
            this.ownLightLayer = !IrisCompat.isShaderPackInUse();
            this.previousLightTexture = RenderSystem.getShaderTexture(2);
        }

        private static PassState begin() {

            float[] color = RenderSystem.getShaderColor();
            PassState state = new PassState(GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                    GL11.glIsEnabled(GL11.GL_DEPTH_TEST), GL11.glIsEnabled(GL11.GL_CULL_FACE),
                    GL11.glIsEnabled(GL11.GL_BLEND), color[0], color[1], color[2], color[3]);
            // Weighted/RenderType draws can disable slot 2 before the next direct interval.
            // Bind it before setDefaultUniforms snapshots Sampler2 for avatar and weapon draws.
            if (state.ownLightLayer) Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
            return state;

        }

        private void applyPipeline(CompiledWeaponScene.RasterStateKey next) {
            if (next.equals(pipeline)) return;
            closeIrisBlend();
            RenderStateScope.apply(RenderStateScope.ApplyMode.FULL,
                    next.transparent(), next.depthWrite(), next.depthTest(), next.doubleSided());
            pipeline = next;
        }

        private void applyShader(ShaderInstance next, VertexBuffer vertexBuffer, Matrix4f weaponRoot) {

            if (this.vertexBuffer != vertexBuffer) {
                if (vertexBuffer != null) vertexBuffer.bind();
                this.vertexBuffer = vertexBuffer;
            }
            if (shader == next) return;
            closeIrisBlend();
            if (shader != null) {
                setTransformOverride(shader, 0);
                shader.clear();
            }
            VertexBufferAccessor accessor = (VertexBufferAccessor) vertexBuffer;
            Matrix4f projection = RenderSystem.getProjectionMatrix();
            if (IrisCompat.isRenderingShadowPass()) projection = IrisCompat.shadowProjectionMatrix(projection);
            next.setDefaultUniforms(accessor == null ? VertexFormat.Mode.TRIANGLES : accessor.gwo$getMode(), RenderSystem.getModelViewMatrix(), projection,
                    Minecraft.getInstance().getWindow());
            RenderSystem.setShader(() -> next);
            next.apply();
            invalidateVanillaTextures();
            if (IrisCompat.isShaderPackInUse() && !IrisCompat.isRenderingShadowPass()) {
                // ExtendedShader.apply() selects the hand framebuffer. Draw buffers must be
                // extended afterwards; doing it before apply modifies the previous framebuffer.
                IrisExtendRT.setUpDrawBuffers();
            }
            if (!IrisCompat.isShaderPackInUse() || IrisCompat.isRenderingShadowPass()) {
                uploadFrameUniforms(next);
            }
            setTransformOverride(next, 1);
            setWeaponRoot(next, weaponRoot, true);
            setInt(next, "GwoEnvironmentLightOnly", 0);

            shader = next;
            materialIndex = -1;
            materialAlpha = Float.NaN;
            materialNeutralPbr = false;
            materialOpticalPbr = false;
            boneBase = Integer.MIN_VALUE;
            instanceBoneSlot = false;

        }

        private void applyBoneBase(ShaderInstance shader, int nextBase) {
            if (boneBase == nextBase) return;
            setInt(shader, "GwoBoneBase", nextBase);
            boneBase = nextBase;
        }

        private void applyInstanceBoneSlot(ShaderInstance shader, boolean enabled) {
            if (instanceBoneSlot == enabled) return;
            setInt(shader, "GwoUseInstanceBoneSlot", enabled ? 1 : 0);
            instanceBoneSlot = enabled;
        }

        private void applyMaterial(int nextIndex, ShaderInstance shader, GltfRenderMaterial material,
                                   float alphaMultiplier, boolean neutralTransparentPbr,
                                   boolean opticalTransparentPbr) {

            if (nextIndex == materialIndex && Float.compare(alphaMultiplier, materialAlpha) == 0
                    && neutralTransparentPbr == materialNeutralPbr
                    && opticalTransparentPbr == materialOpticalPbr) {
                beginIrisBlendIfNeeded(neutralTransparentPbr, opticalTransparentPbr);

                return;
            }
            if (nextIndex != materialIndex || neutralTransparentPbr != materialNeutralPbr
                    || opticalTransparentPbr != materialOpticalPbr) {
                if (IrisCompat.isShaderPackInUse()) {
                    countTextureBinds(PbrTextureBinder.bindTrackedMaterial(material, DEFAULT_TEXTURE));
                } else {
                    int previousActiveTexture = GlStateManager._getActiveTexture();
                    int executed = 0;
                    executed += bindVanillaTextureUnit(0, material.textureOrDefault(0, DEFAULT_TEXTURE));
                    executed += bindVanillaTextureUnit(1, material.textureOrDefault(1, DEFAULT_TEXTURE));
                    executed += bindVanillaTextureUnit(3, material.textureOrDefault(3, DEFAULT_TEXTURE));
                    executed += bindVanillaTextureUnit(4, material.textureOrDefault(4, DEFAULT_TEXTURE));
                    executed += bindVanillaTextureUnit(5, material.textureOrDefault(5, DEFAULT_TEXTURE));
                    executed += bindVanillaTextureUnit(6, material.textureOrDefault(6, DEFAULT_TEXTURE));
                    GlStateManager._activeTexture(previousActiveTexture);
                    countTextureBinds(executed);
                }
                if (IrisCompat.isShaderPackInUse() && !IrisCompat.isRenderingShadowPass()) {
                    // Iris snapshots PBR sampler bindings while ExtendedShader.apply() runs. The
                    // direct path changes material after activating the shared shader, therefore
                    // refresh it without clear(); clearing removes Iris's live sampler listeners.
                    closeIrisBlend();
                    shader.apply();
                    uploadFrameUniforms(shader);
                    IrisExtendRT.setUpDrawBuffers();
                    // The tracked diffuse binding above intentionally lets Iris select the
                    // material's PBR holder. Transparent structural surfaces must replace that
                    // holder only after ExtendedShader.apply(); applying the shader rebinds its
                    // samplers and would otherwise undo the neutral pair.
                    if (neutralTransparentPbr) IrisCompat.bindNeutralPbrTextures();
                    else if (opticalTransparentPbr && material.diffuse() != null) {
                        IrisCompat.bindPbrTextures(Minecraft.getInstance().getTextureManager()
                                .getTexture(material.diffuse()));
                    }
                    beginIrisBlendIfNeeded(neutralTransparentPbr, opticalTransparentPbr);

                }
            }
            GltfMaterialUniformUploader.upload(
                    shader, material, alphaMultiplier, opticalTransparentPbr);

            materialIndex = nextIndex;
            materialAlpha = alphaMultiplier;
            materialNeutralPbr = neutralTransparentPbr;
            materialOpticalPbr = opticalTransparentPbr;

        }

        private void beginIrisBlendIfNeeded(boolean isolateStructuralGlass, boolean opticalSurface) {
            if (irisBlend != null || pipeline == null
                    || !IrisCompat.isShaderPackInUse() || IrisCompat.isRenderingShadowPass()) return;
            // Iris must write lens normal/specular outputs with its own blend state for
            // shader-pack sky reflections. The emission-only override is for non-optical draws.
            if (opticalSurface) return;
            // Iris chooses the hand framebuffer and its draw-buffer layout in shader.apply().
            // Capture and isolate the MRT state only afterwards; doing this in applyPipeline()
            // operated on the previous framebuffer and allowed glass to alpha-blend encoded
            // normal/specular outputs, collapsing the rounds behind it into a bright colour mass.
            irisBlend = isolateStructuralGlass ? IrisTransparentBlendState.begin(true)
                    : IrisTransparentBlendState.beginEmissionOnly(pipeline.transparent());
        }

        private void closeIrisBlend() {
            if (irisBlend == null) return;
            irisBlend.close();
            irisBlend = null;
        }

        private void invalidateVanillaTextures() {
            vanillaUnit0 = vanillaUnit1 = vanillaUnit3 = vanillaUnit4 = vanillaUnit5 = vanillaUnit6 = null;
        }

        private int bindVanillaTextureUnit(int unit, ResourceLocation texture) {
            ResourceLocation previous = switch (unit) {
                case 0 -> vanillaUnit0;
                case 1 -> vanillaUnit1;
                case 3 -> vanillaUnit3;
                case 4 -> vanillaUnit4;
                case 5 -> vanillaUnit5;
                case 6 -> vanillaUnit6;
                default -> null;
            };
            if (sameTexture(previous, texture)) return 0;
            bindTextureUnit(unit, texture);
            switch (unit) {
                case 0 -> vanillaUnit0 = texture;
                case 1 -> vanillaUnit1 = texture;
                case 3 -> vanillaUnit3 = texture;
                case 4 -> vanillaUnit4 = texture;
                case 5 -> vanillaUnit5 = texture;
                case 6 -> vanillaUnit6 = texture;
                default -> { }
            }
            return 1;
        }

        @Override
        public void close() {
            closeIrisBlend();
            if (shader != null) {
                setInt(shader, "GwoEnvironmentLightOnly", 0);
                setInt(shader, "GwoBoneBase", 0);
                setInt(shader, "GwoUseInstanceBoneSlot", 0);
                setWeaponRoot(shader, null, false);
                setTransformOverride(shader, 0);
                shader.clear();
            }
            invalidateVanillaTextures();
            VertexBuffer.unbind();
            RenderStateScope.restore(red, green, blue, alpha,
                    depthMask, depthTest, cull, blend);
            if (ownLightLayer) {
                int activeTexture = GlStateManager._getActiveTexture();
                RenderSystem.setShaderTexture(2, previousLightTexture);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 2);
                GlStateManager._bindTexture(previousLightTexture);
                GlStateManager._activeTexture(activeTexture);
            }
        }
    }

}
