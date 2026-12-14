package com.sgr792.gwo.client.render.gpu;

import com.mojang.blaze3d.shaders.Uniform;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL20;

/** Uploads the shared GWO material uniform contract for every GPU renderer. */
public final class GltfMaterialUniformUploader {
    private static final Map<Integer, Map<String, Integer>> UNIFORM_LOCATIONS = new HashMap<>();

    private GltfMaterialUniformUploader() {}

    public static void upload(ShaderInstance shader, GltfRenderMaterial material,
                              float alphaMultiplier, boolean opticalSurface) {
        if (shader == null || material == null) return;
        AnimatedSurfaceShader.upload(shader, material);
        bindIrisEmission(shader, material);
        setInt(shader, "GwoHasNormalMap", material.hasNormal() ? 1 : 0);
        setInt(shader, "GwoHasSpecularMap", material.hasSpecular() ? 1 : 0);
        setInt(shader, "GwoHasRoughnessMap", material.hasRoughness() ? 1 : 0);
        setInt(shader, "GwoHasMetallicMap", material.hasMetallic() ? 1 : 0);
        setInt(shader, "GwoHasEmissiveMap", material.hasEmissive() ? 1 : 0);
        // Vanilla drops reflective sidecars, so compiled optical classification can preserve the
        // authored glass-lighting path independently of the routed material instance.
        setInt(shader, "GwoOpticalSurface", opticalSurface || material.opticalSurface() ? 1 : 0);
        setFloat(shader, "GwoSpecularStrength", material.specularStrength());
        setFloat(shader, "GwoRoughnessValue", material.roughnessValue());
        setFloat(shader, "GwoMetallicValue", material.metallicValue());
        setFloat(shader, "GwoEmissiveStrength", material.emissiveStrength()
                * com.sgr792.gwo.client.render.fx.WeaponHeatEffects.emission(material.emissive()));
        setFloat(shader, "GwoHeatRedShift", com.sgr792.gwo.client.render.fx.WeaponHeatEffects.redShift(material.emissive()));
        setFloat(shader, "GwoEmissionSweep", EmissionSweep.phaseFor(material.emissive()));
        setFloat(shader, "GwoAlpha", material.alpha() * alphaMultiplier);
    }

    private static void bindIrisEmission(ShaderInstance shader, GltfRenderMaterial material) {
        if (!material.hasEmissive() || !com.sgr792.gwo.compat.IrisCompat.isShaderPackInUse()) return;
        int location = uniformLocation(shader.getId(), "GwoEmissiveSampler");
        if (location < 0) return;
        // apply() has installed Iris's allocated sampler unit. Bind the current material there;
        // never assume a fixed slot, which may belong to shadows or another pack resource.
        int unit = GL20.glGetUniformi(shader.getId(), location);
        if (unit < 3) return;
        int previous = com.mojang.blaze3d.platform.GlStateManager._getActiveTexture();
        try {
            int texture = net.minecraft.client.Minecraft.getInstance().getTextureManager()
                    .getTexture(material.emissive()).getId();
            com.mojang.blaze3d.platform.GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0 + unit);
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(texture);
        } finally {
            com.mojang.blaze3d.platform.GlStateManager._activeTexture(previous);
        }
    }

    public static void clear() {
        UNIFORM_LOCATIONS.clear();
    }

    private static void setInt(ShaderInstance shader, String name, int value) {
        Uniform uniform = shader.getUniform(name);
        if (uniform != null) {
            uniform.set(value);
            uniform.upload();
            return;
        }
        int location = uniformLocation(shader.getId(), name);
        if (location >= 0) GL20.glUniform1i(location, value);
    }

    private static void setFloat(ShaderInstance shader, String name, float value) {
        Uniform uniform = shader.getUniform(name);
        if (uniform != null) {
            uniform.set(value);
            uniform.upload();
            return;
        }
        int location = uniformLocation(shader.getId(), name);
        if (location >= 0) GL20.glUniform1f(location, value);
    }

    private static int uniformLocation(int shaderProgram, String name) {
        return UNIFORM_LOCATIONS.computeIfAbsent(shaderProgram, ignored -> new HashMap<>())
                .computeIfAbsent(name, uniform -> GL20.glGetUniformLocation(shaderProgram, uniform));
    }
}
