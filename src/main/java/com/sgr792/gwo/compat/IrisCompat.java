package com.sgr792.gwo.compat;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL13;

public final class IrisCompat {
    private static Class<?> irisApiClass;
    private static Object irisApiInstance;
    private static java.lang.reflect.Method isShaderPackInUseMethod;
    private static java.lang.reflect.Method isRenderingShadowPassMethod;
    private static java.lang.reflect.Field shadowProjectionField;
    private static boolean preloadedTextureLoaderRegistered;
    private static Object defaultPbrHolder;
    private static java.lang.reflect.Method defaultNormalTextureMethod;
    private static java.lang.reflect.Method defaultSpecularTextureMethod;
    private static boolean defaultPbrLookupAttempted;
    private static WarmupShaderAccess warmupShaderAccess;
    private static final java.util.Set<AbstractTexture> preparedPbrTextures =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final java.util.Set<Class<?>> brokenBufferAccess =
            java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final ClassValue<BufferAccess> bufferAccess = new ClassValue<>() {
        @Override
        protected BufferAccess computeValue(Class<?> type) {
            java.lang.reflect.Method endBatch = null;
            java.lang.reflect.Method original = null;
            for (java.lang.reflect.Method method : type.getMethods()) {
                if (method.getParameterCount() != 0) continue;
                if ("endBatch".equals(method.getName())) endBatch = method;
                else if ("getOriginal".equals(method.getName())) original = method;
            }
            return new BufferAccess(endBatch, original);
        }
    };

    static {
        try {
            irisApiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            java.lang.reflect.Method getInstanceMethod = irisApiClass.getMethod("getInstance");
            irisApiInstance = getInstanceMethod.invoke(null);
            isShaderPackInUseMethod = irisApiClass.getMethod("isShaderPackInUse");
            isRenderingShadowPassMethod = irisApiClass.getMethod("isRenderingShadowPass");
            Class<?> shadowRendererClass = Class.forName("net.irisshaders.iris.shadows.ShadowRenderer");
            shadowProjectionField = shadowRendererClass.getDeclaredField("PROJECTION");
            shadowProjectionField.setAccessible(true);
        } catch (Throwable failure) {
            if (!isIrisApiAbsent(failure)) {
                IrisCompatLog.warnOnce("initialization", failure);
            }
            irisApiClass = null;
            irisApiInstance = null;
            isShaderPackInUseMethod = null;
            isRenderingShadowPassMethod = null;
            shadowProjectionField = null;
        }
    }

    private IrisCompat() {
    }

    private static EntityCapture entityCapture;

    private record EntityCapture(Object state, java.lang.reflect.Method entity,
                                 java.lang.reflect.Method blockEntity, java.lang.reflect.Method item) {}

    private static synchronized EntityCapture entityCapture() throws ReflectiveOperationException {
        if (entityCapture == null) {
            Class<?> type = Class.forName("net.irisshaders.iris.uniforms.CapturedRenderingState");
            entityCapture = new EntityCapture(type.getField("INSTANCE").get(null),
                    type.getMethod("getCurrentRenderedEntity"),
                    type.getMethod("getCurrentRenderedBlockEntity"),
                    type.getMethod("getCurrentRenderedItem"));
        }
        return entityCapture;
    }

    /** Read live IDs for each draw, matching Iris's unsigned-short vertex encoding. */
    public static void drawNative(com.sgr792.gwo.media.RuntimeDrawable drawable, int segment,
                                  byte[] visibility) throws java.io.IOException {
        if (!isShaderPackInUse()) {
            if (visibility == null) drawable.draw(segment);
            else drawable.drawWeighted(segment, visibility);
            return;
        }
        try {
            EntityCapture capture = entityCapture();
            int entity = ((Integer) capture.entity().invoke(capture.state())) & 0xffff;
            int block = ((Integer) capture.blockEntity().invoke(capture.state())) & 0xffff;
            int item = ((Integer) capture.item().invoke(capture.state())) & 0xffff;
            if (visibility == null) drawable.draw(segment, entity, block, item);
            else drawable.drawWeighted(segment, visibility, entity, block, item);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException failure) {
            throw new java.io.IOException("Cannot capture Iris native entity IDs", failure);
        }
    }

    /** Native palettes keep bone transforms inside the DLL; only the model root crosses JNI. */
    public static void drawNativePosed(com.sgr792.gwo.media.RuntimeDrawable drawable,
            com.sgr792.gwo.media.RuntimePose pose, int segment, float[] root, int light,
            byte[] visibility) throws java.io.IOException {
        drawNativePosed(drawable,pose,segment,root,light,visibility,false);
    }
    public static void drawNativePosed(com.sgr792.gwo.media.RuntimeDrawable drawable,
            com.sgr792.gwo.media.RuntimePose pose, int segment, float[] root, int light,
            byte[] visibility, boolean localRigid) throws java.io.IOException {
        int entity = 0, block = 0, item = 0;
        if (isShaderPackInUse()) {
            try {
                EntityCapture capture = entityCapture();
                entity = ((Integer) capture.entity().invoke(capture.state())) & 0xffff;
                block = ((Integer) capture.blockEntity().invoke(capture.state())) & 0xffff;
                item = ((Integer) capture.item().invoke(capture.state())) & 0xffff;
            } catch (ReflectiveOperationException | LinkageError | ClassCastException failure) {
                throw new java.io.IOException("Cannot capture Iris native entity IDs", failure);
            }
        }
        if (localRigid) drawable.drawLocalRigid(pose, segment, root, light, visibility, entity, block, item);
        else drawable.drawPosed(pose, segment, root, light, visibility, entity, block, item);
    }

    public static void drawNativeArms(com.sgr792.gwo.media.RuntimeDrawable drawable,
            com.sgr792.gwo.media.RuntimePose target, com.sgr792.gwo.media.RuntimePose owner,
            int segment, float[] root, int light, byte[] visibility, boolean slim) throws java.io.IOException {
        int entity = 0, block = 0, item = 0;
        if (isShaderPackInUse()) {
            try {
                EntityCapture capture = entityCapture();
                entity = ((Integer) capture.entity().invoke(capture.state())) & 0xffff;
                block = ((Integer) capture.blockEntity().invoke(capture.state())) & 0xffff;
                item = ((Integer) capture.item().invoke(capture.state())) & 0xffff;
            } catch (ReflectiveOperationException | LinkageError | ClassCastException failure) {
                throw new java.io.IOException("Cannot capture Iris arm entity IDs", failure);
            }
        }
        drawable.drawArms(target, owner, segment, root, light, visibility, slim, entity, block, item);
    }

    public static boolean isShaderPackInUse() {
        if (irisApiClass == null || irisApiInstance == null || isShaderPackInUseMethod == null) {
            return false;
        }
        try {
            return (boolean) isShaderPackInUseMethod.invoke(irisApiInstance);
        } catch (Throwable failure) {
            IrisCompatLog.warnOnce("shader-pack query", failure);
            return false;
        }
    }

    public static boolean isRenderingShadowPass() {
        if (irisApiClass == null || irisApiInstance == null || isRenderingShadowPassMethod == null) {
            return false;
        }
        try {
            return (boolean) isRenderingShadowPassMethod.invoke(irisApiInstance);
        } catch (Throwable failure) {
            IrisCompatLog.warnOnce("shadow-pass query", failure);
            return false;
        }
    }

    /** Resolve a real Iris program when preparation runs after its world/hand phase. */
    public static net.minecraft.client.renderer.ShaderInstance warmupShader(boolean firstPerson) {
        try {
            WarmupShaderAccess access = warmupShaderAccess;
            if (access == null) {
                Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
                Class<?> manager = Class.forName("net.irisshaders.iris.pipeline.PipelineManager");
                Class<?> pipeline = Class.forName("net.irisshaders.iris.pipeline.ShaderRenderingPipeline");
                Class<?> map = Class.forName("net.irisshaders.iris.pipeline.programs.ShaderMap");
                Class<?> key = Class.forName("net.irisshaders.iris.pipeline.programs.ShaderKey");
                access = new WarmupShaderAccess(iris.getMethod("getPipelineManager"),
                        manager.getMethod("getPipelineNullable"), pipeline,
                        pipeline.getMethod("getShaderMap"), map.getMethod("getShader", key),
                        key.getField("HAND_CUTOUT_DIFFUSE").get(null),
                        key.getField("ENTITIES_CUTOUT_DIFFUSE").get(null));
                warmupShaderAccess = access;
            }
            // Do not retain the pipeline, map or ShaderInstance across pack reloads.
            Object manager = access.manager().invoke(null);
            Object pipeline = access.pipeline().invoke(manager);
            if (!access.pipelineType().isInstance(pipeline)) return null;
            Object map = access.shaderMap().invoke(pipeline);
            return (net.minecraft.client.renderer.ShaderInstance) access.shader().invoke(map,
                    firstPerson ? access.handKey() : access.entityKey());
        } catch (ReflectiveOperationException | LinkageError | ClassCastException failure) {
            throw new IllegalStateException("Cannot resolve Iris weapon shader for resource preparation", failure);
        }
    }

    private record WarmupShaderAccess(java.lang.reflect.Method manager,
                                     java.lang.reflect.Method pipeline, Class<?> pipelineType,
                                     java.lang.reflect.Method shaderMap, java.lang.reflect.Method shader,
                                     Object handKey, Object entityKey) {}

    /**
     * Flushes the active hand buffer before changing framebuffer-global state such as stencil.
     * Iris replaces Minecraft's ordinary BufferSource with a fully buffered implementation on
     * some pipelines, so keep this boundary reflective and version independent.
     */
    public static void flush(MultiBufferSource buffers) {
        if (buffers == null) return;
        Object current = buffers;
        for (int depth = 0; depth < 8 && current != null; depth++) {
            if (current instanceof MultiBufferSource.BufferSource source) {
                source.endBatch();
                return;
            }
            Class<?> type = current.getClass();
            if (brokenBufferAccess.contains(type)) return;
            BufferAccess access = bufferAccess.get(type);
            try {
                if (access.endBatch() != null) {
                    access.endBatch().invoke(current);
                    return;
                }
                if (access.original() == null) return;
                Object original = access.original().invoke(current);
                if (original == current) return;
                current = original;
            } catch (ReflectiveOperationException | LinkageError failure) {
                brokenBufferAccess.add(type);
                IrisCompatLog.warnOnce("buffer flush", failure);
                return;
            }
        }
    }

    private record BufferAccess(java.lang.reflect.Method endBatch,
                                java.lang.reflect.Method original) {}

    /**
     * Iris 1.8 registers its PBR loader by exact texture class. Minecraft's asynchronous warmup
     * replaces a cold {@code SimpleTexture} with {@code PreloadedTexture}; without this bridge the
     * same resource randomly loses normal/specular maps depending on which world loads it first.
     */
    public static void preparePreloadedTexturePbr(AbstractTexture texture) {
        if (texture == null || !isShaderPackInUse()
                || !"net.minecraft.client.renderer.texture.PreloadedTexture"
                .equals(texture.getClass().getName())) return;
        try {
            if (!preloadedTextureLoaderRegistered) {
                Class<?> registryClass = Class.forName(
                        "net.irisshaders.iris.pbr.loader.PBRTextureLoaderRegistry");
                Class<?> loaderInterface = Class.forName(
                        "net.irisshaders.iris.pbr.loader.PBRTextureLoader");
                Class<?> loaderClass = Class.forName(
                        "net.irisshaders.iris.pbr.loader.SimplePBRLoader");
                Object registry = registryClass.getField("INSTANCE").get(null);
                Object loader = loaderClass.getConstructor().newInstance();
                registryClass.getMethod("register", Class.class, loaderInterface)
                        .invoke(registry, texture.getClass(), loader);
                preloadedTextureLoaderRegistered = true;
            }
            synchronized (preparedPbrTextures) {
                if (!preparedPbrTextures.add(texture)) return;
            }
            // Discard an earlier default-holder result so the newly registered loader is queried.
            Class<?> managerClass = Class.forName(
                    "net.irisshaders.iris.pbr.texture.PBRTextureManager");
            Object manager = managerClass.getField("INSTANCE").get(null);
            managerClass.getMethod("onDeleteTexture", int.class).invoke(manager, texture.getId());
        } catch (ReflectiveOperationException | LinkageError failure) {
            IrisCompatLog.warnOnce("preloaded-texture PBR preparation", failure);
            // Iris remains optional; its normal compatibility route is used when internals differ.
        }
    }

    /**
     * Uses Iris's neutral flat normal/specular pair for a transparent structural surface.
     *
     * <p>Iris derives PBR sidecars from the diffuse resource name. That is correct for opaque gun
     * geometry, but a transparent magazine window often shares the gun atlas and must not inherit
     * the metal data stored at the same UVs. Leaving those sidecars active makes shader packs
     * accumulate a bright coloured reflection over the rounds visible through the window.</p>
     */
    public static void bindNeutralPbrTextures() {
        if (!isShaderPackInUse()) return;
        try {
            ensureDefaultPbrLookup();
            if (defaultPbrHolder == null || defaultNormalTextureMethod == null
                    || defaultSpecularTextureMethod == null) return;
            Object normal = defaultNormalTextureMethod.invoke(defaultPbrHolder);
            Object specular = defaultSpecularTextureMethod.invoke(defaultPbrHolder);
            if (normal instanceof AbstractTexture normalTexture
                    && specular instanceof AbstractTexture specularTexture) {
                int previousActiveTexture = GlStateManager._getActiveTexture();
                try {
                    bindTextureUnit(1, normalTexture.getId());
                    bindTextureUnit(2, specularTexture.getId());
                } finally {
                    GlStateManager._activeTexture(previousActiveTexture);
                }
            }
        } catch (ReflectiveOperationException | LinkageError failure) {
            IrisCompatLog.warnOnce("neutral PBR binding", failure);
            // Iris remains optional; do not disturb its standard bindings on unsupported builds.
        }
    }

    /**
     * Rebinds the exact normal/specular pair Iris resolved for a diffuse texture.
     *
     * <p>This is required for an optical surface that shares its diffuse atlas with the opaque
     * weapon. Re-selecting the same diffuse GL id does not notify Iris's texture tracker, so its
     * auxiliary samplers may still be empty when the transparent lens pass begins.</p>
     */
    public static boolean bindPbrTextures(AbstractTexture diffuseTexture) {
        if (diffuseTexture == null || !isShaderPackInUse()) return false;
        try {
            Class<?> managerClass = Class.forName(
                    "net.irisshaders.iris.pbr.texture.PBRTextureManager");
            Class<?> holderClass = Class.forName(
                    "net.irisshaders.iris.pbr.texture.PBRTextureHolder");
            Object manager = managerClass.getField("INSTANCE").get(null);
            Object holder = managerClass.getMethod("getHolder", int.class)
                    .invoke(manager, diffuseTexture.getId());
            if (holder == null) return false;
            Object normal = holderClass.getMethod("normalTexture").invoke(holder);
            Object specular = holderClass.getMethod("specularTexture").invoke(holder);
            if (!(normal instanceof AbstractTexture normalTexture)
                    || !(specular instanceof AbstractTexture specularTexture)) return false;
            int previousActiveTexture = GlStateManager._getActiveTexture();
            try {
                bindTextureUnit(1, normalTexture.getId());
                bindTextureUnit(2, specularTexture.getId());
            } finally {
                GlStateManager._activeTexture(previousActiveTexture);
            }
            return true;
        } catch (ReflectiveOperationException | LinkageError failure) {
            IrisCompatLog.warnOnce("material PBR binding", failure);
            return false;
        }
    }

    private static void bindTextureUnit(int unit, int textureId) {
        RenderSystem.setShaderTexture(unit, textureId);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(textureId);
    }

    private static synchronized void ensureDefaultPbrLookup() throws ReflectiveOperationException {
        if (defaultPbrLookupAttempted) return;
        defaultPbrLookupAttempted = true;
        Class<?> managerClass = Class.forName(
                "net.irisshaders.iris.pbr.texture.PBRTextureManager");
        Class<?> holderClass = Class.forName(
                "net.irisshaders.iris.pbr.texture.PBRTextureHolder");
        Object manager = managerClass.getField("INSTANCE").get(null);
        // An unknown GL id deliberately resolves to Iris's live default holder. The holder reads
        // the manager's current textures, so it remains valid across shader-pack reloads.
        defaultPbrHolder = managerClass.getMethod("getHolder", int.class).invoke(manager, -1);
        defaultNormalTextureMethod = holderClass.getMethod("normalTexture");
        defaultSpecularTextureMethod = holderClass.getMethod("specularTexture");
    }

    public static Matrix4f shadowProjectionMatrix(Matrix4f fallback) {
        return shadowMatrix(shadowProjectionField, fallback);
    }

    private static Matrix4f shadowMatrix(java.lang.reflect.Field field, Matrix4f fallback) {
        if (field == null) {
            return fallback;
        }
        try {
            Object value = field.get(null);
            if (value instanceof Matrix4f matrix) {
                return matrix;
            }
        } catch (Throwable failure) {
            IrisCompatLog.warnOnce("shadow projection lookup", failure);
        }
        return fallback;
    }

    private static boolean isIrisApiAbsent(Throwable failure) {
        return failure instanceof ClassNotFoundException
                && "net.irisshaders.iris.api.v0.IrisApi".equals(failure.getMessage());
    }
}
