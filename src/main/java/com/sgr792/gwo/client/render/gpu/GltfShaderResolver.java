package com.sgr792.gwo.client.render.gpu;

import com.sgr792.gwo.client.render.GwoRenderPass;
import com.sgr792.gwo.compat.IrisCompat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;

/** Selects the shared weapon material shader for Buffered and Direct GPU submissions. */
public final class GltfShaderResolver {
    // Resource preparation and draws share the render thread. This override is scoped to
    // preparation only; normal draws keep Iris's contextual hand/entity/shadow selection.
    private static ShaderInstance warmupShader;
    private GltfShaderResolver() {}

    public static ShaderInstance resolve(GltfRenderMaterial material, GwoRenderPass pass,
                                         boolean shaderPackInUse) {
        if (warmupShader != null) return warmupShader;
        // Every shader-pack-visible weapon surface must be written by Iris, including transparent
        // and emissive materials, so it reaches the active hand/entity framebuffer and composite.
        if (PbrBindingPolicy.usesShaderPackMaterial(pass, shaderPackInUse)) {
            return GameRenderer.getRendertypeEntityCutoutShader();
        }
        return GwoShaders.entityCutoutBoneUbo();
    }

    public static WarmupScope beginWarmup(GwoRenderPass pass, boolean shaderPackInUse) {
        ShaderInstance selected = PbrBindingPolicy.usesShaderPackMaterial(pass, shaderPackInUse)
                ? IrisCompat.warmupShader(pass == GwoRenderPass.FIRST_PERSON)
                : GwoShaders.entityCutoutBoneUbo();
        return selected == null ? null : useWarmupShader(selected);
    }

    static WarmupScope useWarmupShader(ShaderInstance selected) {
        java.util.Objects.requireNonNull(selected);
        WarmupScope scope = new WarmupScope(warmupShader);
        warmupShader = selected;
        return scope;
    }

    public static final class WarmupScope implements AutoCloseable {
        private final ShaderInstance previous;
        private boolean closed;

        private WarmupScope(ShaderInstance previous) { this.previous = previous; }

        @Override
        public void close() {
            if (closed) return;
            warmupShader = previous;
            closed = true;
        }
    }
}
