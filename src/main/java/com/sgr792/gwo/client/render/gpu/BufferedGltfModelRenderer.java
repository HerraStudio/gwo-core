package com.sgr792.gwo.client.render.gpu;
import com.sgr792.gwo.media.RuntimeDrawable;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.sgr792.gwo.compat.IrisCompat;
import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.camera.GunWeaponStatus;
import com.sgr792.gwo.client.model.bone.BoneMeshModel;
import com.sgr792.gwo.client.model.bone.BoneVertex;
import com.sgr792.gwo.client.render.GwoRenderPass;
import com.sgr792.gwo.client.render.IrisExtendRT;
import com.sgr792.gwo.client.render.direct.DirectRendererGuard;
import com.sgr792.gwo.client.runtime.RuntimeBoneRenderStatus;
import com.sgr792.gwo.mixin.VertexBufferAccessor;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;

public final class BufferedGltfModelRenderer {
    private static final boolean ENABLED = !Boolean.getBoolean("gwo.disableBufferedGpuModel");
    private static final boolean CHECK_GL_ERRORS = Boolean.getBoolean("gwo.checkGpuRenderErrors");
    private static final int MAX_BONES = 256;
    private static final int UBO_BINDING_POINT = 7;
    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final int UBO_FLOATS_PER_BONE = 32;
    /*
     * Iris extends NEW_ENTITY while BufferBuilder is constructed, adding mc_midTexCoord and
     * at_tangent to the uploaded VBO. A buffer created before a shader pack is enabled therefore
     * cannot safely be reused by an Iris entity shader.
     */
    private static final Map<Object, BufferedModel> BUFFERS = new IdentityHashMap<>();
    private static boolean bufferLayoutInitialized;
    private static boolean irisBufferLayout;
    private static final FloatBuffer BONE_BUFFER = BufferUtils.createFloatBuffer(MAX_BONES * UBO_FLOATS_PER_BONE);
    private static final UboUploadCache UBO_UPLOAD_CACHE = new UboUploadCache();
    private static final Map<Integer, Map<String, Integer>> UNIFORM_LOCATIONS = new HashMap<>();
    private static int lastShaderProgram = -1;
    private static int lastMaterialShaderProgram = -1;
    private static MaterialUniformState lastMaterialUniforms;
    private static int transformOverrideShaderProgram = -1;
    private static int transformOverrideLocation = -2;
    private static int muzzleFlashShaderProgram = -1;
    private static int muzzleFlashPositionLocation = -2;
    private static int muzzleFlashIntensityLocation = -2;
    private static int muzzleFlashRadiusLocation = -2;
    private static String drawSource = "unknown";
    private static boolean disabledForSession;
    private static GwoRenderPass renderPass = GwoRenderPass.WORLD_ITEM;
    private static final RenderBatchTracker BATCH_TRACKER = new RenderBatchTracker();

    private BufferedGltfModelRenderer() {}

    public static GwoRenderPass renderPass() {
        return renderPass;
    }

    public static void setRenderPass(GwoRenderPass pass) {
        GwoRenderPass next = pass == null ? GwoRenderPass.WORLD_ITEM : pass;
        invalidateBatchAdjacency();
        renderPass = next;
    }

    public static DrawSourceScope drawSource(String source) {
        BATCH_TRACKER.enterSourceScope();
        String previous = drawSource;
        drawSource = source == null || source.isBlank() ? "unknown" : source;
        return new DrawSourceScope(previous);
    }

    /** Static protected models use native bind transforms, including weighted skins. */
    public static boolean renderNativeRest(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                            Matrix4f root, int packedLight) {
        return renderNativeRest(model,material,root,packedLight,null);
    }
    public static boolean renderNativeRest(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                            Matrix4f root, int packedLight, String localBone) {
        if (!ENABLED || disabledForSession || model == null || !model.hasNativePose()
                || invalidMaterial(material) || root == null) return untrackedFailure();
        DirectRendererGuard.assertLegacySubmissionAllowed(drawSource);
        ShaderInstance shader = GltfShaderResolver.resolve(material, renderPass, IrisCompat.isShaderPackInUse());
        if (shader == null || !ensureUbo(shader)) return untrackedFailure();
        NativeModelDraw draw = NativeModelDraw.get(model);
        if (!draw.hasGeometry() || localBone != null && !draw.hasPart(localBone)) return untrackedFailure();
        RenderType type = TransparencyPolicy.isTransparent(material)
                ? RenderType.entityTranslucent(material.diffuse()) : RenderType.entityCutoutNoCull(material.diffuse());
        invalidateBatchAdjacency();
        try {
            drawWithShader(type, material, shader, null, false, () -> { if(localBone==null)draw.drawRest(root,packedLight);else draw.drawRestPart(root,packedLight,localBone); });
            return true;
        } finally { invalidateBatchAdjacency(); }
    }

    /** Animated protected root and transparent surfaces share the normal material/pass setup. */
    public static boolean renderNativePose(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
            com.sgr792.gwo.media.RuntimePose pose, Matrix4f root, int packedLight,
            BoneSegmentVisibility visible) {
        return renderNativeSurfaces(model,material,pose,root,packedLight,(bone,mesh)->true,visible);
    }

    public static boolean renderNativeSurfaces(GltfModelCache.BakedGltfModel model,GltfRenderMaterial material,
            com.sgr792.gwo.media.RuntimePose pose,Matrix4f root,int packedLight,
            java.util.function.BiPredicate<String,String> surfaces,BoneSegmentVisibility visible) {
        if (!ENABLED || disabledForSession || model == null || !model.hasNativePose()
                || invalidMaterial(material) || root == null || pose == null) return untrackedFailure();
        DirectRendererGuard.assertLegacySubmissionAllowed(drawSource);
        ShaderInstance shader = GltfShaderResolver.resolve(material, renderPass, IrisCompat.isShaderPackInUse());
        if (shader == null || !ensureUbo(shader)) return untrackedFailure();
        NativeModelDraw draw = NativeModelDraw.get(model);
        if (!draw.hasGeometry()) return untrackedFailure();
        RenderType type = TransparencyPolicy.isTransparent(material)
                ? RenderType.entityTranslucent(material.diffuse()) : RenderType.entityCutoutNoCull(material.diffuse());
        invalidateBatchAdjacency();
        try {
            drawWithShader(type, material, shader, null, false,
                    () -> draw.drawSurfaces(pose, root, packedLight, surfaces, visible == null ? null : visible::visible));
            return true;
        } finally { invalidateBatchAdjacency(); }
    }

    public static boolean warmup(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material) {
        if (model == null || model.isEmpty() || invalidMaterial(material)) return untrackedFailure();
        try (GltfShaderResolver.WarmupScope scope = GltfShaderResolver.beginWarmup(
                renderPass, IrisCompat.isShaderPackInUse())) {
            if (scope == null) return untrackedFailure();
            return warmupWithShader(model, material);
        }
    }

    private static boolean warmupWithShader(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material) {
        Matrix4f zeroScalePose = new Matrix4f().scaling(0.0F);
        if (model.hasNativePose()) return renderNativeRest(model, material, zeroScalePose, LightTexture.FULL_BRIGHT);
        RenderType renderType = TransparencyPolicy.isTransparent(material)
                ? RenderType.entityTranslucent(material.diffuse())
                : RenderType.entityCutoutNoCull(material.diffuse());
        if (model.boneMeshModel() != null) {
            return renderBoneMatrices(model, material, zeroScalePose, LightTexture.FULL_BRIGHT,
                    boneName -> {
                        GltfModelCache.NodeInfo info = model.nodeInfo(boneName);
                        return info == null ? new Matrix4f() : info.globalTransform();
                    },
                    (boneName, meshName) -> true,
                    renderType);
        }
        return render(model, material, zeroScalePose, LightTexture.FULL_BRIGHT,
                (BoneMatrixProvider) bone -> new Matrix4f(),
                (BoneVisibility) bone -> true);
    }

    public static boolean render(GltfModelCache.BakedGltfModel model, ResourceLocation texture,
                                 Matrix4f poseMatrix, int packedLight,
                                 BoneMatrixProvider matrixProvider, BoneVisibility visibility) {
        return render(model, GltfRenderMaterial.of(texture), poseMatrix, packedLight, matrixProvider, visibility);
    }

    public static boolean render(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                 Matrix4f poseMatrix, int packedLight,
                                 BoneMatrixProvider matrixProvider, BoneVisibility visibility) {
        return renderInternal(model, material, poseMatrix, packedLight, null, matrixProvider, visibility);
    }

    public static boolean render(GltfModelCache.BakedGltfModel model, ResourceLocation texture,
                                 Matrix4f poseMatrix, int packedLight,
                                 RuntimeStatusProvider statusProvider, BoneVisibility visibility) {
        return render(model, GltfRenderMaterial.of(texture), poseMatrix, packedLight, statusProvider, visibility);
    }

    public static boolean render(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                 Matrix4f poseMatrix, int packedLight,
                                 RuntimeStatusProvider statusProvider, BoneVisibility visibility) {
        return renderInternal(model, material, poseMatrix, packedLight, statusProvider, null, visibility);
    }

    public static boolean renderBoneModel(GltfModelCache.BakedGltfModel model, ResourceLocation texture,
                                          Matrix4f poseMatrix, int packedLight,
                                          BoneNameStatusProvider statusProvider,
                                          BoneNameVisibility visibility) {
        return renderBoneModel(model, GltfRenderMaterial.of(texture), poseMatrix, packedLight, statusProvider, visibility);
    }

    public static boolean renderBoneModel(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                          Matrix4f poseMatrix, int packedLight,
                                          BoneNameStatusProvider statusProvider,
                                          BoneNameVisibility visibility) {
        return renderBoneInternal(model, material, poseMatrix, packedLight, statusProvider, visibility,
                RenderType.entityCutoutNoCull(material.diffuse()));
    }

    public static boolean renderBoneModel(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                          Matrix4f poseMatrix, int packedLight,
                                          BoneNameStatusProvider statusProvider,
                                          BoneSegmentVisibility visibility) {
        return renderBoneInternal(model, material, poseMatrix, packedLight, statusProvider, visibility,
                RenderType.entityCutoutNoCull(material.diffuse()));
    }

    public static boolean renderBoneModel(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                          Matrix4f poseMatrix, int packedLight,
                                          BoneNameStatusProvider statusProvider,
                                          BoneNameVisibility visibility,
                                          RenderType renderType) {
        return renderBoneInternal(model, material, poseMatrix, packedLight, statusProvider, visibility, renderType);
    }

    public static boolean renderBoneModel(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                          Matrix4f poseMatrix, int packedLight,
                                          BoneNameStatusProvider statusProvider,
                                          BoneSegmentVisibility visibility,
                                          RenderType renderType) {
        return renderBoneInternal(model, material, poseMatrix, packedLight, statusProvider, visibility, renderType);
    }

    public static boolean renderBoneMatrices(GltfModelCache.BakedGltfModel model, ResourceLocation texture,
                                             Matrix4f poseMatrix, int packedLight,
                                             BoneNameMatrixProvider matrixProvider,
                                             BoneNameVisibility visibility) {
        return renderBoneMatrices(model, GltfRenderMaterial.of(texture), poseMatrix, packedLight, matrixProvider, visibility);
    }

    public static boolean renderBoneMatrices(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                             Matrix4f poseMatrix, int packedLight,
                                             BoneNameMatrixProvider matrixProvider,
                                             BoneNameVisibility visibility) {
        return renderBoneMatrixInternal(model, material, poseMatrix, packedLight, matrixProvider, visibility,
                RenderType.entityCutoutNoCull(material.diffuse()));
    }

    public static boolean renderBoneMatrices(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                             Matrix4f poseMatrix, int packedLight,
                                             BoneNameMatrixProvider matrixProvider,
                                             BoneSegmentVisibility visibility) {
        return renderBoneMatrixInternal(model, material, poseMatrix, packedLight, matrixProvider, visibility,
                RenderType.entityCutoutNoCull(material.diffuse()));
    }

    public static boolean renderBoneMatrices(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                             Matrix4f poseMatrix, int packedLight,
                                             BoneNameMatrixProvider matrixProvider,
                                             BoneNameVisibility visibility,
                                             RenderType renderType) {
        return renderBoneMatrixInternal(model, material, poseMatrix, packedLight, matrixProvider, visibility,
                renderType);
    }

    public static boolean renderBoneMatrices(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                             Matrix4f poseMatrix, int packedLight,
                                             BoneNameMatrixProvider matrixProvider,
                                             BoneSegmentVisibility visibility,
                                             RenderType renderType) {
        return renderBoneMatrixInternal(model, material, poseMatrix, packedLight, matrixProvider, visibility,
                renderType);
    }

    public static boolean renderBoneMeshModel(Object bufferKey, BoneMeshModel model, GltfRenderMaterial material,
                                              Matrix4f poseMatrix, int packedLight,
                                              BoneNameMatrixProvider matrixProvider,
                                              BoneSegmentVisibility visibility,
                                              RenderType renderType) {
        if (bufferKey == null || model == null || model.isEmpty()) return untrackedFailure();
        return renderBoneMeshInternal(bufferKey, model, material, poseMatrix, packedLight, matrixProvider,
                visibility, renderType);
    }

    private static boolean renderInternal(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                          Matrix4f poseMatrix, int packedLight,
                                          RuntimeStatusProvider statusProvider,
                                          BoneMatrixProvider matrixProvider, BoneVisibility visibility) {
        if (!ENABLED || disabledForSession || model.jmeRuntime() == null || invalidMaterial(material)) {
            return untrackedFailure();
        }
        ShaderInstance shader = GltfShaderResolver.resolve(
                material, renderPass, IrisCompat.isShaderPackInUse());
        if (shader == null) return untrackedFailure();
        BufferedModel buffer = activeBuffers().computeIfAbsent(model,
                ignored -> upload(model));
        if (buffer == null || buffer.invalid() || buffer.boneCount() == 0
                || buffer.boneCount() > MAX_BONES) {
            return untrackedFailure();
        }
        if (!ensureUbo(shader)) return untrackedFailure();
        if (statusProvider != null) {
            buffer.updateStatuses(poseMatrix, packedLight, statusProvider, visibility, true);
        } else {
            buffer.updateStatuses(poseMatrix, packedLight, matrixProvider, visibility, true);
        }
        long uboGeneration = uploadStatuses(buffer, false);
        RenderType renderType = RenderType.entityCutoutNoCull(material.diffuse());
        drainGlErrors();
        drawBuffered(renderType, material, shader, buffer, false, uboGeneration);
        if (CHECK_GL_ERRORS && GL11.glGetError() != GL11.GL_NO_ERROR) {
            disabledForSession = true;
            return untrackedFailure();
        }
        return true;
    }

    private static boolean renderBoneInternal(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                              Matrix4f poseMatrix, int packedLight,
                                              BoneNameStatusProvider statusProvider,
                                              BoneNameVisibility visibility,
                                              RenderType renderType) {
        return renderBoneInternal(model, material, poseMatrix, packedLight, statusProvider,
                (boneName, meshName) -> visibility.visible(boneName), renderType);
    }

    private static boolean renderBoneInternal(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                              Matrix4f poseMatrix, int packedLight,
                                              BoneNameStatusProvider statusProvider,
                                              BoneSegmentVisibility visibility,
                                              RenderType renderType) {
        if (!ENABLED || disabledForSession || model.boneMeshModel() == null || invalidMaterial(material)) {
            return untrackedFailure();
        }
        ShaderInstance shader = GltfShaderResolver.resolve(
                material, renderPass, IrisCompat.isShaderPackInUse());
        if (shader == null) return untrackedFailure();
        BufferedModel buffer = activeBuffers().computeIfAbsent(model,
                ignored -> upload(model));
        if (buffer == null || buffer.invalid() || buffer.boneCount() == 0
                || buffer.boneCount() > MAX_BONES) {
            return untrackedFailure();
        }
        if (!ensureUbo(shader)) return untrackedFailure();
        buffer.updateStatuses(poseMatrix, packedLight, statusProvider, visibility, false);
        if (!buffer.hasVisibleStatus()) return untrackedFailure();
        long uboGeneration = uploadStatuses(buffer, true);
        drainGlErrors();
        drawBuffered(renderType, material, shader, buffer, true, uboGeneration);
        if (CHECK_GL_ERRORS && GL11.glGetError() != GL11.GL_NO_ERROR) {
            disabledForSession = true;
            return untrackedFailure();
        }
        return true;
    }

    private static boolean renderBoneMatrixInternal(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                                    Matrix4f poseMatrix, int packedLight,
                                                    BoneNameMatrixProvider matrixProvider,
                                                    BoneNameVisibility visibility,
                                                    RenderType renderType) {
        if (!ENABLED || disabledForSession || model.boneMeshModel() == null || invalidMaterial(material)) {
            return untrackedFailure();
        }
        ShaderInstance shader = GltfShaderResolver.resolve(
                material, renderPass, IrisCompat.isShaderPackInUse());
        if (shader == null) return untrackedFailure();
        BufferedModel buffer = activeBuffers().computeIfAbsent(model,
                ignored -> upload(model));
        if (buffer == null || buffer.invalid() || buffer.boneCount() == 0
                || buffer.boneCount() > MAX_BONES) {
            return untrackedFailure();
        }
        if (!ensureUbo(shader)) return untrackedFailure();
        buffer.updateStatuses(poseMatrix, packedLight, matrixProvider, visibility, true);
        if (!buffer.hasVisibleStatus()) return untrackedFailure();
        long uboGeneration = uploadStatuses(buffer, false);
        drainGlErrors();
        drawBuffered(renderType, material, shader, buffer, false, uboGeneration);
        if (CHECK_GL_ERRORS && GL11.glGetError() != GL11.GL_NO_ERROR) {
            disabledForSession = true;
            return untrackedFailure();
        }
        return true;
    }

    private static boolean renderBoneMatrixInternal(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material,
                                                    Matrix4f poseMatrix, int packedLight,
                                                    BoneNameMatrixProvider matrixProvider,
                                                    BoneSegmentVisibility visibility,
                                                    RenderType renderType) {
        if (!ENABLED || disabledForSession || model.boneMeshModel() == null || invalidMaterial(material)) {
            return untrackedFailure();
        }
        return renderBoneMeshInternal(model, model.boneMeshModel(), material, poseMatrix, packedLight, matrixProvider,
                visibility, renderType);
    }

    private static boolean renderBoneMeshInternal(Object bufferKey, BoneMeshModel boneMeshModel,
                                                  GltfRenderMaterial material,
                                                  Matrix4f poseMatrix, int packedLight,
                                                  BoneNameMatrixProvider matrixProvider,
                                                  BoneSegmentVisibility visibility,
                                                  RenderType renderType) {
        if (!ENABLED || disabledForSession || boneMeshModel == null || boneMeshModel.isEmpty()
                || invalidMaterial(material)) return untrackedFailure();
        ShaderInstance shader = GltfShaderResolver.resolve(
                material, renderPass, IrisCompat.isShaderPackInUse());
        if (shader == null) return untrackedFailure();
        BufferedModel buffer = activeBuffers().computeIfAbsent(bufferKey,
                ignored -> bufferKey instanceof GltfModelCache.BakedGltfModel baked && baked.hasNativeDrawable()
                        ? uploadNative(baked) : uploadBoneMesh(boneMeshModel));
        if (buffer == null || buffer.invalid() || buffer.boneCount() == 0
                || buffer.boneCount() > MAX_BONES) {
            return untrackedFailure();
        }
        if (!ensureUbo(shader)) return untrackedFailure();
        buffer.updateStatuses(poseMatrix, packedLight, matrixProvider, visibility, false);
        if (!buffer.hasVisibleStatus()) return untrackedFailure();
        long uboGeneration = uploadStatuses(buffer, true);
        drainGlErrors();
        drawBuffered(renderType, material, shader, buffer, true, uboGeneration);
        if (CHECK_GL_ERRORS && GL11.glGetError() != GL11.GL_NO_ERROR) {
            disabledForSession = true;
            return untrackedFailure();
        }
        return true;
    }

    public static void clear() {
        closeBuffers();
        bufferLayoutInitialized = false;
        UBO_UPLOAD_CACHE.clear();
        clearShaderBindings();
    }

    /** Iris may reuse OpenGL program names after destroying a world pipeline. */
    public static void clearShaderBindings() {
        GwoFirstPersonDirectRenderer.clearShaderBindings();
        WeightedGltfMeshRenderer.clearShaderBindings();
        UNIFORM_LOCATIONS.clear();
        GltfMaterialUniformUploader.clear();
        lastShaderProgram = -1;
        lastMaterialShaderProgram = -1;
        lastMaterialUniforms = null;
        transformOverrideShaderProgram = -1;
        transformOverrideLocation = -2;
        muzzleFlashShaderProgram = -1;
        muzzleFlashPositionLocation = -2;
        muzzleFlashIntensityLocation = -2;
        muzzleFlashRadiusLocation = -2;
        invalidateBatchAdjacency();
        disabledForSession = false;
    }

    private static Map<Object, BufferedModel> activeBuffers() {
        boolean irisActive = IrisCompat.isShaderPackInUse();
        if (!bufferLayoutInitialized) {
            bufferLayoutInitialized = true;
            irisBufferLayout = irisActive;
        } else if (irisBufferLayout != irisActive) {
            /*
             * Shader-pack changes are rare and require a different vertex stride. Drop the old
             * layout instead of retaining two complete GPU copies of every gun and attachment.
             */
            closeBuffers();
            UBO_UPLOAD_CACHE.clear();
            invalidateBatchAdjacency();
            irisBufferLayout = irisActive;
        }
        /*
         * Constructing BufferBuilder with NEW_ENTITY while Iris is active is intentional:
         * MixinBufferBuilder upgrades it to IrisVertexFormats.ENTITY and computes a smooth
         * tangent (including handedness) for every emitted GLB triangle.
         */
        return BUFFERS;
    }

    private static void closeBuffers() {
        BUFFERS.values().forEach(BufferedModel::close);
        BUFFERS.clear();
    }

    public static void clearOnRenderThread() {
        if (RenderSystem.isOnRenderThread()) clear();
        else RenderSystem.recordRenderCall(BufferedGltfModelRenderer::clear);
    }

    public static void invalidateBatchAdjacency() {
        BATCH_TRACKER.invalidate();
    }

    private static boolean untrackedFailure() {
        invalidateBatchAdjacency();
        return false;
    }

    private static BufferedModel upload(GltfModelCache.BakedGltfModel model) {
        if (model.hasNativeDrawable()) return uploadNative(model);
        if (model.boneMeshModel() != null && !model.boneMeshModel().isEmpty()) {
            return uploadBoneMesh(model.boneMeshModel());
        }
        ArrayList<Integer> bones = new ArrayList<>();
        int vertexCount = 0;
        for (GltfModelCache.NodeMesh nodeMesh : model.nodeMeshes()) {
            for (GltfModelCache.Section section : nodeMesh.sections()) {
                if (section.dominantJoint() < 0 || section.triangles().isEmpty()) continue;
                bones.add(section.dominantJoint());
                vertexCount += section.triangles().size() * 3;
            }
        }
        if (vertexCount == 0 || bones.size() > MAX_BONES) return null;
        int vertexSize = DefaultVertexFormat.NEW_ENTITY.getVertexSize();
        try (ByteBufferBuilder byteBuffer = new ByteBufferBuilder(vertexCount * vertexSize)) {
            BufferBuilder builder = new BufferBuilder(byteBuffer, VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.NEW_ENTITY);
            int boneSlot = 0;
        for (GltfModelCache.NodeMesh nodeMesh : model.nodeMeshes()) {
            for (GltfModelCache.Section section : nodeMesh.sections()) {
                if (section.dominantJoint() < 0 || section.triangles().isEmpty()) continue;
                    for (GltfModelCache.Triangle triangle : section.triangles()) {
                        emit(builder, triangle.a(), boneSlot);
                        emit(builder, triangle.b(), boneSlot);
                        emit(builder, triangle.c(), boneSlot);
                    }
                    boneSlot++;
                }
            }
            VertexBuffer vertexBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            vertexBuffer.bind();
            try {
                vertexBuffer.upload(builder.buildOrThrow());
            } finally {
                VertexBuffer.unbind();
            }
            int[] boneArray = new int[bones.size()];
            for (int i = 0; i < bones.size(); i++) {
                boneArray[i] = bones.get(i);
            }
            return new BufferedModel(vertexBuffer, boneArray, vertexCount);
        }
    }

    private static BufferedModel uploadBoneMesh(BoneMeshModel model) {
        if (model.nativeOnly()) throw new IllegalStateException("Native geometry requires its owning drawable");
        int vertexCount = model.vertexCount();
        if (vertexCount == 0 || model.renderableSegments().size() > MAX_BONES) return null;
        int vertexSize = DefaultVertexFormat.NEW_ENTITY.getVertexSize();
        try (ByteBufferBuilder byteBuffer = new ByteBufferBuilder(vertexCount * vertexSize)) {
            BufferBuilder builder = new BufferBuilder(byteBuffer, VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.NEW_ENTITY);
            ArrayList<String> boneNames = new ArrayList<>();
            ArrayList<String> meshNames = new ArrayList<>();
            ArrayList<Integer> vertexStarts = new ArrayList<>();
            ArrayList<Integer> vertexCounts = new ArrayList<>();
            int boneSlot = 0;
            for (BoneMeshModel.Segment segment : model.renderableSegments()) {
                vertexStarts.add(segment.vertexStart());
                vertexCounts.add(segment.vertexCount());
                for (BoneVertex vertex : segment.vertices()) {
                    emit(builder, vertex, boneSlot);
                }
                boneNames.add(segment.boneName());
                meshNames.add(segment.meshName());
                boneSlot++;
            }
            VertexBuffer vertexBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            vertexBuffer.bind();
            try {
                vertexBuffer.upload(builder.buildOrThrow());
            } finally {
                VertexBuffer.unbind();
            }
            return new BufferedModel(vertexBuffer, boneNames.toArray(String[]::new),
                    meshNames.toArray(String[]::new), toIntArray(vertexStarts), toIntArray(vertexCounts),
                    vertexCount);
        }
    }

    private static BufferedModel uploadNative(GltfModelCache.BakedGltfModel model) {
        if (IrisCompat.isShaderPackInUse()) throw new IllegalStateException("Native mesh Iris adapter is not implemented");
        RuntimeDrawable drawable = model.openNativeDrawable();
        var segments = drawable.segments();
        BufferedModel buffer = new BufferedModel(null,
                segments.stream().map(RuntimeDrawable.Segment::boneName).toArray(String[]::new),
                segments.stream().map(RuntimeDrawable.Segment::meshName).toArray(String[]::new),
                segments.stream().mapToInt(RuntimeDrawable.Segment::vertexStart).toArray(),
                segments.stream().mapToInt(RuntimeDrawable.Segment::vertexCount).toArray(),
                segments.stream().mapToInt(RuntimeDrawable.Segment::vertexCount).sum());
        buffer.nativeDrawable = drawable;
        return buffer;
    }

    private static int[] toIntArray(List<Integer> values) {
        int[] result = new int[values.size()];
        for (int i = 0; i < values.size(); i++) {
            result[i] = values.get(i);
        }
        return result;
    }

    private static void emit(BufferBuilder builder, GltfModelCache.Vertex vertex, int boneSlot) {
        builder.addVertex(vertex.localPosition().x, vertex.localPosition().y, vertex.localPosition().z)
                .setColor(255, 255, 255, 255)
                .setUv(vertex.uv().x, vertex.uv().y)
                .setUv1(boneSlot, 0)
                .setLight(0x00F000F0)
                .setNormal(vertex.normal().x, vertex.normal().y, vertex.normal().z);
    }

    private static void emit(BufferBuilder builder, BoneVertex vertex, int boneSlot) {
        builder.addVertex(vertex.x(), vertex.y(), vertex.z())
                .setColor(255, 255, 255, 255)
                .setUv(vertex.u(), vertex.v())
                .setUv1(boneSlot, 0)
                .setLight(0x00F000F0)
                .setNormal(vertex.normalX(), vertex.normalY(), vertex.normalZ());
    }

    private static boolean ensureUbo(ShaderInstance shader) {
        int shaderProgram = shader.getId();
        if (shaderProgram == 0) return false;
        if (shaderProgram != lastShaderProgram) {
            int blockIndex = GL31.glGetUniformBlockIndex(shaderProgram, "GwoBoneUBO");
            if (blockIndex == GL31.GL_INVALID_INDEX) {
                lastShaderProgram = -1;
                return false;
            }
            GL31.glUniformBlockBinding(shaderProgram, blockIndex, UBO_BINDING_POINT);
            lastShaderProgram = shaderProgram;
        }
        return true;
    }

    private static boolean invalidMaterial(GltfRenderMaterial material) {
        return material == null || material.diffuse() == null;
    }

    private static void drawBuffered(RenderType renderType, GltfRenderMaterial material, ShaderInstance shader,
                                     BufferedModel buffer, boolean drawVisibleRanges, long uboGeneration) {
            DirectRendererGuard.assertLegacySubmissionAllowed(drawSource);
            material = PbrBindingPolicy.route(material, IrisCompat.isShaderPackInUse());

            boolean batchCompatible = recordBatchCandidate(renderType, material, shader, buffer,
                    drawVisibleRanges, uboGeneration);
            drawWithShader(renderType, material, shader, buffer.vertexBuffer(), batchCompatible, () -> {
                if (buffer.nativeDrawable != null) buffer.drawNative(drawVisibleRanges);
                else if (drawVisibleRanges && buffer.hasSegmentRanges())
                    drawVisibleSegments((VertexBufferAccessor) buffer.vertexBuffer(), buffer);
                else drawElements((VertexBufferAccessor) buffer.vertexBuffer(), buffer.vertexCount(), 0);
            });
    }

    private static void drawWithShader(RenderType renderType, GltfRenderMaterial material, ShaderInstance shader,
                                       VertexBuffer vertexBuffer, boolean batchCompatible, Runnable submission) {
            material = PbrBindingPolicy.route(material, IrisCompat.isShaderPackInUse());
            renderType.setupRenderState();
            bindMaterialTextures(material, batchCompatible);
            if (vertexBuffer != null) vertexBuffer.bind();
            float[] shaderColor = RenderSystem.getShaderColor();
            float previousR = shaderColor[0];
            float previousG = shaderColor[1];
            float previousB = shaderColor[2];
            float previousA = shaderColor[3];
            boolean previousDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            boolean previousDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            boolean previousCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            boolean previousBlend = GL11.glIsEnabled(GL11.GL_BLEND);
            IrisTransparentBlendState.Scope transparentBlend = null;
            boolean shaderApplied = false;
            try {
                RenderStateScope.apply(RenderStateScope.ApplyMode.RESTRICT_ONLY,
                        TransparencyPolicy.isTransparent(material), material.depthWrite(),
                        material.depthTest(), material.doubleSided());
                RenderSystem.setShaderColor(previousR, previousG, previousB, previousA);
                VertexBufferAccessor accessor = (VertexBufferAccessor) vertexBuffer;
                Matrix4f modelView = RenderSystem.getModelViewMatrix();
                Matrix4f projection = RenderSystem.getProjectionMatrix();
                if (IrisCompat.isRenderingShadowPass()) {
                    projection = IrisCompat.shadowProjectionMatrix(projection);
                }
                shader.setDefaultUniforms(accessor == null ? VertexFormat.Mode.TRIANGLES : accessor.gwo$getMode(), modelView, projection, Minecraft.getInstance().getWindow());
                if (IrisCompat.isRenderingShadowPass() && shader.PROJECTION_MATRIX != null) {
                    shader.PROJECTION_MATRIX.set(IrisCompat.shadowProjectionMatrix(projection));
                }
                shader.apply();
                shaderApplied = true;

                setTransformOverride(shader, 1);
                uploadMaterialUniformsIfNeeded(shader, material, batchCompatible);
                uploadMuzzleFlashUniforms(shader);
                if (PbrBindingPolicy.usesExtendedTargets(renderPass,
                        IrisCompat.isShaderPackInUse(), IrisCompat.isRenderingShadowPass())) {
                    // Preparation may reach this hand FBO before a visible hand draw has
                    // installed our extra attachment. Extend only after binding this FBO.
                    IrisExtendRT.ensureMuzzleAttachment();
                    IrisExtendRT.setUpDrawBuffers();
                }
                if (PbrBindingPolicy.usesTransparentBlend(material, renderPass,
                        IrisCompat.isShaderPackInUse(), IrisCompat.isRenderingShadowPass())) {
                    transparentBlend = IrisTransparentBlendState.begin(renderPass == GwoRenderPass.FIRST_PERSON);
                }
                if (transparentBlend == null && PbrBindingPolicy.usesExtendedTargets(renderPass,
                        IrisCompat.isShaderPackInUse(), IrisCompat.isRenderingShadowPass())) {
                    transparentBlend = IrisTransparentBlendState.beginEmissionOnly(material.transparent());
                }
                submission.run();
            } finally {
                if (shaderApplied) {
                    setTransformOverride(shader, 0);
                    shader.clear();
                }
                if (transparentBlend != null) {
                    transparentBlend.close();
                }
                RenderStateScope.restore(previousR, previousG, previousB, previousA,
                        previousDepthMask, previousDepthTest, previousCull, previousBlend);
                VertexBuffer.unbind();
                renderType.clearRenderState();
            }
    }

    private static boolean recordBatchCandidate(RenderType renderType, GltfRenderMaterial material,
                                                ShaderInstance shader, BufferedModel buffer,
                                                boolean drawVisibleRanges, long uboGeneration) {

        VertexBufferAccessor accessor = (VertexBufferAccessor) buffer.vertexBuffer();
        RenderBatchKey.DrawState drawState = new RenderBatchKey.DrawState(accessor == null ? VertexFormat.Mode.TRIANGLES : accessor.gwo$getMode(),
                accessor == null ? VertexFormat.IndexType.INT : accessor.gwo$getIndexType(), buffer.vertexCount(), drawRangeSignature(buffer, drawVisibleRanges));
        RenderBatchKey candidate = RenderBatchKey.of(renderPass, renderType, shader.getId(), buffer, drawState,
                material, TransparencyPolicy.isTransparent(material), drawSource, IrisCompat.isRenderingShadowPass(),
                buffer, uboGeneration);
        RenderBatchTracker.Decision decision = BATCH_TRACKER.record(candidate);

        return decision.reuseMaterialBindings();
    }

    private static long drawRangeSignature(BufferedModel buffer, boolean drawVisibleRanges) {
        long hash = 1125899906842597L;
        if (!drawVisibleRanges || !buffer.hasSegmentRanges()) {
            return hash * 31 + buffer.vertexCount();
        }
        for (BoneRenderStatus status : buffer.statuses()) {
            if (!status.visible || status.vertexStart < 0 || status.vertexCount <= 0) continue;
            hash = hash * 31 + status.vertexStart;
            hash = hash * 31 + status.vertexCount;
        }
        return hash;
    }

    private static void bindMaterialTextures(GltfRenderMaterial material, boolean skipIfAlreadyBound) {
        if (PbrBindingPolicy.usesShaderPackMaterial(renderPass, IrisCompat.isShaderPackInUse())) {
            PbrTextureBinder.bindTrackedMaterial(material, DEFAULT_TEXTURE);
            return;
        }
        if (skipIfAlreadyBound) {

            return;
        }
        RenderSystem.setShaderTexture(0, material.textureOrDefault(0, DEFAULT_TEXTURE));
        RenderSystem.setShaderTexture(1, material.textureOrDefault(1, DEFAULT_TEXTURE));
        RenderSystem.setShaderTexture(3, material.textureOrDefault(3, DEFAULT_TEXTURE));
        RenderSystem.setShaderTexture(4, material.textureOrDefault(4, DEFAULT_TEXTURE));
        RenderSystem.setShaderTexture(5, material.textureOrDefault(5, DEFAULT_TEXTURE));
        RenderSystem.setShaderTexture(6, material.textureOrDefault(6, DEFAULT_TEXTURE));

    }

    private static void drawElements(VertexBufferAccessor accessor, int vertexCount, int indexOffset) {
        VertexFormat.IndexType indexType = accessor.gwo$getIndexType();
        GlStateManager._drawElements(accessor.gwo$getMode().asGLMode, vertexCount,
                indexType.asGLType, (long) indexOffset * indexType.bytes);
    }

    private static void drawVisibleSegments(VertexBufferAccessor accessor, BufferedModel buffer) {
        int rangeStart = -1;
        int rangeCount = 0;
        for (BoneRenderStatus status : buffer.statuses()) {
            if (!status.visible || status.vertexStart < 0 || status.vertexCount <= 0) {
                if (rangeStart >= 0) {
                    drawElements(accessor, rangeCount, rangeStart);
                    rangeStart = -1;
                    rangeCount = 0;
                }
                continue;
            }
            if (rangeStart >= 0 && status.vertexStart == rangeStart + rangeCount) {
                rangeCount += status.vertexCount;
                continue;
            }
            if (rangeStart >= 0) drawElements(accessor, rangeCount, rangeStart);
            rangeStart = status.vertexStart;
            rangeCount = status.vertexCount;
        }
        if (rangeStart >= 0) drawElements(accessor, rangeCount, rangeStart);
    }

    private static void setTransformOverride(ShaderInstance shader, int value) {
        // The legacy palette already contains the complete weapon root matrix. Reset the direct
        // renderer's separate-root switch because Iris shader programs are shared across paths.
        setIntUniform(shader, "GwoUseWeaponRoot", 0);
        setIntUniform(shader, "GwoBoneBase", 0);
        Uniform uniform = shader.getUniform("GwoDoTransformOverride");
        if (uniform != null) {
            uniform.set(value);
            uniform.upload();
            return;
        }
        int location = transformOverrideLocation(shader);
        if (location != -1) {
            GL20.glUniform1i(location, value);
        }
    }

    private static int transformOverrideLocation(ShaderInstance shader) {
        int shaderId = shader.getId();
        if (shaderId != transformOverrideShaderProgram) {
            transformOverrideShaderProgram = shaderId;
            transformOverrideLocation = GL20.glGetUniformLocation(shaderId, "GwoDoTransformOverride");
        }
        return transformOverrideLocation;
    }

    private static void uploadMaterialUniformsIfNeeded(ShaderInstance shader, GltfRenderMaterial material,
                                                       boolean batchCompatible) {
        int shaderProgram = shader.getId();
        MaterialUniformState state = MaterialUniformState.of(material);
        if (material.animatedSurface() == null && batchCompatible && shaderProgram == lastMaterialShaderProgram && state.equals(lastMaterialUniforms)) {
            return;
        }
        GltfMaterialUniformUploader.upload(shader, material, 1.0F, false);

        lastMaterialShaderProgram = shaderProgram;
        lastMaterialUniforms = state;
    }

    private static void setIntUniform(ShaderInstance shader, String name, int value) {
        Uniform uniform = shader.getUniform(name);
        if (uniform != null) {
            uniform.set(value);
            uniform.upload();
            return;
        }
        int location = uniformLocation(shader.getId(), name);
        if (location != -1) {
            GL20.glUniform1i(location, value);
        }
    }

    private static int uniformLocation(int shaderProgram, String name) {
        return UNIFORM_LOCATIONS.computeIfAbsent(shaderProgram, ignored -> new HashMap<>())
                .computeIfAbsent(name, uniform -> GL20.glGetUniformLocation(shaderProgram, uniform));
    }

    private static long uploadStatuses(BufferedModel buffer, boolean drawVisibleRanges) {
            BoneRenderStatus[] statuses = buffer.statuses();
            boolean hasSegmentRanges = buffer.hasSegmentRanges();
            long hash = statusHash(statuses, drawVisibleRanges, hasSegmentRanges);
            int bufferUboId = buffer.ensureUbo();
            if (bufferUboId == -1) {
                return hash;
            }
            if (UBO_UPLOAD_CACHE.isReusable(buffer, hash)) {
                GL31.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, UBO_BINDING_POINT, bufferUboId);

                return hash;
            }

            BONE_BUFFER.clear();
            for (BoneRenderStatus status : statuses) {
                BonePaletteWriter.putMatrix(BONE_BUFFER, status.transform);
                loadMat3(status.normal);
                BONE_BUFFER.put((float) (status.packedLight & 0xFFFF));
                BONE_BUFFER.put((float) ((status.packedLight >> 16) & 0xFFFF));
                BONE_BUFFER.put(UboUploadPolicy.visibleUniform(drawVisibleRanges, hasSegmentRanges, status.visible));
                BONE_BUFFER.put(0.0F);
            }
            BONE_BUFFER.flip();
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, bufferUboId);
            GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER, 0, BONE_BUFFER);
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
            GL31.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, UBO_BINDING_POINT, bufferUboId);
            UBO_UPLOAD_CACHE.markUploaded(buffer, hash);
            return hash;
    }

    private static long statusHash(BoneRenderStatus[] statuses, boolean drawVisibleRanges, boolean hasSegmentRanges) {
        long hash = 1125899906842597L;
        boolean hashVisibility = UboUploadPolicy.hashVisibility(drawVisibleRanges, hasSegmentRanges);
        for (BoneRenderStatus status : statuses) {
            hash = hash * 31 + status.packedLight;
            if (hashVisibility) {
                hash = hash * 31 + (status.visible ? 1 : 0);
            }
            hash = hashMatrix(hash, status.transform);
        }
        return hash;
    }

    private static long hashMatrix(long hash, Matrix4f matrix) {
        hash = hash * 31 + Float.floatToIntBits(matrix.m00());
        hash = hash * 31 + Float.floatToIntBits(matrix.m01());
        hash = hash * 31 + Float.floatToIntBits(matrix.m02());
        hash = hash * 31 + Float.floatToIntBits(matrix.m03());
        hash = hash * 31 + Float.floatToIntBits(matrix.m10());
        hash = hash * 31 + Float.floatToIntBits(matrix.m11());
        hash = hash * 31 + Float.floatToIntBits(matrix.m12());
        hash = hash * 31 + Float.floatToIntBits(matrix.m13());
        hash = hash * 31 + Float.floatToIntBits(matrix.m20());
        hash = hash * 31 + Float.floatToIntBits(matrix.m21());
        hash = hash * 31 + Float.floatToIntBits(matrix.m22());
        hash = hash * 31 + Float.floatToIntBits(matrix.m23());
        hash = hash * 31 + Float.floatToIntBits(matrix.m30());
        hash = hash * 31 + Float.floatToIntBits(matrix.m31());
        hash = hash * 31 + Float.floatToIntBits(matrix.m32());
        hash = hash * 31 + Float.floatToIntBits(matrix.m33());
        return hash;
    }

    private static void uploadMuzzleFlashUniforms(ShaderInstance shader) {
        int shaderId = shader.getId();
        if (shaderId != muzzleFlashShaderProgram) {
            muzzleFlashShaderProgram = shaderId;
            muzzleFlashPositionLocation = GL20.glGetUniformLocation(shaderId, "MuzzleFlashPosition");
            muzzleFlashIntensityLocation = GL20.glGetUniformLocation(shaderId, "MuzzleFlashIntensity");
            muzzleFlashRadiusLocation = GL20.glGetUniformLocation(shaderId, "MuzzleFlashRadius");
        }
        if (muzzleFlashPositionLocation == -1 || muzzleFlashIntensityLocation == -1
                || muzzleFlashRadiusLocation == -1) return;
        GunWeaponStatus status = GunWeaponStatus.INSTANCE;
        float intensity = status.muzzleFlashIntensity();
        if (intensity <= 0.0F) {
            GL20.glUniform1f(muzzleFlashIntensityLocation, 0.0F);
            return;
        }
        org.joml.Vector3f position = status.muzzleFlashPosition();
        if (position == null) {
            GL20.glUniform1f(muzzleFlashIntensityLocation, 0.0F);
            return;
        }
        GL20.glUniform3f(muzzleFlashPositionLocation, position.x, position.y, position.z);
        GL20.glUniform1f(muzzleFlashIntensityLocation, intensity);
        GL20.glUniform1f(muzzleFlashRadiusLocation, status.muzzleFlashRadius());
    }

    private static void loadMat3(Matrix3f matrix) {
        BONE_BUFFER.put(matrix.m00()).put(matrix.m01()).put(matrix.m02()).put(0.0F);
        BONE_BUFFER.put(matrix.m10()).put(matrix.m11()).put(matrix.m12()).put(0.0F);
        BONE_BUFFER.put(matrix.m20()).put(matrix.m21()).put(matrix.m22()).put(0.0F);
    }

    private static void drainGlErrors() {
        if (!CHECK_GL_ERRORS) {
            return;
        }
        while (GL11.glGetError() != GL11.GL_NO_ERROR) {
        }
    }

    @FunctionalInterface
    public interface BoneMatrixProvider {
        Matrix4f matrix(int bone);
    }

    @FunctionalInterface
    public interface BoneVisibility {
        boolean visible(int bone);
    }

    @FunctionalInterface
    public interface RuntimeStatusProvider {
        RuntimeBoneRenderStatus status(int bone);
    }

    @FunctionalInterface
    public interface BoneNameStatusProvider {
        RuntimeBoneRenderStatus status(String boneName);
    }

    @FunctionalInterface
    public interface BoneNameMatrixProvider {
        Matrix4f matrix(String boneName);
    }

    @FunctionalInterface
    public interface BoneNameVisibility {
        boolean visible(String boneName);
    }

    @FunctionalInterface
    public interface BoneSegmentVisibility {
        boolean visible(String boneName, String meshName);
    }

    @FunctionalInterface
    public interface JointMatrixProvider {
        Matrix4f matrix(String jointName);
    }

    public static final class DrawSourceScope implements AutoCloseable {
        private final String previous;
        private boolean closed;

        private DrawSourceScope(String previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            drawSource = previous;
            BATCH_TRACKER.exitSourceScope();
        }
    }

    private record MaterialUniformState(boolean hasNormal, boolean hasSpecular, boolean hasRoughness,
                                        boolean hasMetallic, boolean hasEmissive,
                                        float specularStrength, float roughnessValue,
                                        float metallicValue, float emissiveStrength,
                                        float alpha, com.sgr792.gwo.content.AnimatedSurfaceSettings animatedSurface) {
        static MaterialUniformState of(GltfRenderMaterial material) {
            return new MaterialUniformState(material.hasNormal(), material.hasSpecular(), material.hasRoughness(),
                    material.hasMetallic(), material.hasEmissive(),
                    material.specularStrength(), material.roughnessValue(),
                    material.metallicValue(), material.emissiveStrength(), material.alpha(), material.animatedSurface());
        }
    }

    private static final class BufferedModel {
        private final VertexBuffer vertexBuffer;
        private com.sgr792.gwo.media.RuntimeDrawable nativeDrawable;
        private boolean invalid() { return nativeDrawable == null && (vertexBuffer == null || vertexBuffer.isInvalid()); }
        private void drawNative(boolean visibleOnly) {
            try {
                for (int i=0;i<statuses.length;i++) if (!visibleOnly || statuses[i].visible) com.sgr792.gwo.compat.IrisCompat.drawNative(nativeDrawable,i,null);
            } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        }
        private final BoneRenderStatus[] statuses;
        private final int vertexCount;
        private int uboId = -1;

        private BufferedModel(VertexBuffer vertexBuffer, int[] bones, int vertexCount) {
            this.vertexBuffer = vertexBuffer;
            this.statuses = new BoneRenderStatus[bones.length];
            this.vertexCount = vertexCount;
            for (int i = 0; i < bones.length; i++) {
                this.statuses[i] = new BoneRenderStatus(bones[i]);
            }
        }

        private BufferedModel(VertexBuffer vertexBuffer, String[] boneNames, String[] meshNames,
                              int[] vertexStarts, int[] vertexCounts, int vertexCount) {
            this.vertexBuffer = vertexBuffer;
            this.statuses = new BoneRenderStatus[boneNames.length];
            this.vertexCount = vertexCount;
            for (int i = 0; i < boneNames.length; i++) {
                String meshName = i >= meshNames.length ? "" : meshNames[i];
                int vertexStart = vertexStarts == null || i >= vertexStarts.length ? -1 : vertexStarts[i];
                int segmentVertexCount = vertexCounts == null || i >= vertexCounts.length ? -1 : vertexCounts[i];
                this.statuses[i] = new BoneRenderStatus(i, boneNames[i], meshName,
                        vertexStart, segmentVertexCount);
            }
        }

        private VertexBuffer vertexBuffer() {
            return vertexBuffer;
        }

        private int boneCount() {
            return statuses.length;
        }

        private int vertexCount() {
            return vertexCount;
        }

        private BoneRenderStatus[] statuses() {
            return statuses;
        }

        private int ensureUbo() {
            if (uboId != -1) {
                return uboId;
            }
            uboId = GL15.glGenBuffers();
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, uboId);
            GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, (long) MAX_BONES * UBO_FLOATS_PER_BONE * Float.BYTES,
                    GL15.GL_DYNAMIC_DRAW);
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
            return uboId;
        }

        private void close() {
            if (vertexBuffer != null) vertexBuffer.close();
            if (nativeDrawable != null) {
                var drawable = nativeDrawable;
                Runnable release = () -> {
                    try { drawable.close(); } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
                };
                if (RenderSystem.isOnRenderThread()) release.run(); else RenderSystem.recordRenderCall(release::run);
                nativeDrawable = null;
            }
            if (uboId != -1) {
                int id = uboId;
                if (RenderSystem.isOnRenderThread()) {
                    GL15.glDeleteBuffers(id);
                } else {
                    RenderSystem.recordRenderCall(() -> GL15.glDeleteBuffers(id));
                }
                uboId = -1;
            }
        }

        private boolean hasSegmentRanges() {
            for (BoneRenderStatus status : statuses) {
                if (status.vertexStart >= 0 && status.vertexCount > 0) return true;
            }
            return false;
        }

        private void updateStatuses(Matrix4f poseMatrix, int packedLight,
                                    BoneMatrixProvider matrixProvider, BoneVisibility visibility,
                                    boolean hideInvisibleInUbo) {
            for (BoneRenderStatus status : statuses) {
                status.update(poseMatrix, packedLight, matrixProvider, visibility, hideInvisibleInUbo);
            }
        }

        private void updateStatuses(Matrix4f poseMatrix, int packedLight,
                                    RuntimeStatusProvider statusProvider, BoneVisibility visibility,
                                    boolean hideInvisibleInUbo) {
            for (BoneRenderStatus status : statuses) {
                status.update(poseMatrix, packedLight, statusProvider, visibility, hideInvisibleInUbo);
            }
        }

        private void updateStatuses(Matrix4f poseMatrix, int packedLight,
                                    BoneNameStatusProvider statusProvider, BoneSegmentVisibility visibility,
                                    boolean hideInvisibleInUbo) {
            for (BoneRenderStatus status : statuses) {
                status.update(poseMatrix, packedLight, statusProvider, visibility, hideInvisibleInUbo);
            }
        }

        private void updateStatuses(Matrix4f poseMatrix, int packedLight,
                                    BoneNameMatrixProvider matrixProvider, BoneNameVisibility visibility,
                                    boolean hideInvisibleInUbo) {
            for (BoneRenderStatus status : statuses) {
                status.update(poseMatrix, packedLight, matrixProvider, visibility, hideInvisibleInUbo);
            }
        }

        private void updateStatuses(Matrix4f poseMatrix, int packedLight,
                                    BoneNameMatrixProvider matrixProvider, BoneSegmentVisibility visibility,
                                    boolean hideInvisibleInUbo) {
            for (BoneRenderStatus status : statuses) {
                status.update(poseMatrix, packedLight, matrixProvider, visibility, hideInvisibleInUbo);
            }
        }

        private boolean hasVisibleStatus() {
            for (BoneRenderStatus status : statuses) {
                if (status.visible) return true;
            }
            return false;
        }

    }

    private static final class BoneRenderStatus {
        private final int bone;
        private final String boneName;
        private final String meshName;
        private final int vertexStart;
        private final int vertexCount;
        private final Matrix4f transform = new Matrix4f();
        private final Matrix3f normal = new Matrix3f();
        private int packedLight;
        private boolean visible;

        private BoneRenderStatus(int bone) {
            this(bone, null, "", -1, -1);
        }

        private BoneRenderStatus(int bone, String boneName, String meshName, int vertexStart, int vertexCount) {
            this.bone = bone;
            this.boneName = boneName;
            this.meshName = meshName == null ? "" : meshName;
            this.vertexStart = vertexStart;
            this.vertexCount = vertexCount;
        }

        private void update(Matrix4f poseMatrix, int packedLight,
                            BoneMatrixProvider matrixProvider, BoneVisibility visibility,
                            boolean hideInvisibleInUbo) {
            updateTransform(poseMatrix, matrixProvider.matrix(bone));
            finishUpdate(packedLight, visibility.visible(bone), hideInvisibleInUbo);
        }

        private void update(Matrix4f poseMatrix, int packedLight,
                            RuntimeStatusProvider statusProvider, BoneVisibility visibility,
                            boolean hideInvisibleInUbo) {
            RuntimeBoneRenderStatus runtime = statusProvider.status(bone);
            updateTransform(poseMatrix, runtime == null ? null : runtime.global());
            finishUpdate(packedLight, runtime != null && runtime.visible() && visibility.visible(bone),
                    hideInvisibleInUbo);
        }

        private void update(Matrix4f poseMatrix, int packedLight,
                            BoneNameStatusProvider statusProvider, BoneSegmentVisibility visibility,
                            boolean hideInvisibleInUbo) {
            RuntimeBoneRenderStatus runtime = statusProvider.status(boneName);
            updateTransform(poseMatrix, runtime == null ? null : runtime.global());
            finishUpdate(packedLight, runtime != null && runtime.visible() && visibility.visible(boneName, meshName),
                    hideInvisibleInUbo);
        }

        private void update(Matrix4f poseMatrix, int packedLight,
                            BoneNameMatrixProvider matrixProvider, BoneNameVisibility visibility,
                            boolean hideInvisibleInUbo) {
            updateTransform(poseMatrix, matrixProvider.matrix(boneName));
            finishUpdate(packedLight, visibility.visible(boneName), hideInvisibleInUbo);
        }

        private void update(Matrix4f poseMatrix, int packedLight,
                            BoneNameMatrixProvider matrixProvider, BoneSegmentVisibility visibility,
                            boolean hideInvisibleInUbo) {
            updateTransform(poseMatrix, matrixProvider.matrix(boneName));
            finishUpdate(packedLight, visibility.visible(boneName, meshName), hideInvisibleInUbo);
        }

        private void updateTransform(Matrix4f poseMatrix, Matrix4f boneMatrix) {
            transform.set(poseMatrix);
            if (boneMatrix != null) transform.mul(boneMatrix);
            normal.set(transform).normal();
        }

        private void finishUpdate(int packedLight, boolean visible, boolean hideInvisibleInUbo) {
            this.packedLight = packedLight;
            this.visible = visible;
            hideTransformIfInvisible(hideInvisibleInUbo);
        }

        private void hideTransformIfInvisible(boolean hideInvisibleInUbo) {
            if (!hideInvisibleInUbo || visible) return;
            transform.zero();
            transform.m30(0.0F);
            transform.m31(-100000.0F);
            transform.m32(0.0F);
            transform.m33(1.0F);
            normal.zero();
        }
    }

}
