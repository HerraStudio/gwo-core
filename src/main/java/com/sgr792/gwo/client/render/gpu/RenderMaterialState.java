package com.sgr792.gwo.client.render.gpu;

public record RenderMaterialState(GltfRenderMaterial shaderPack, GltfRenderMaterial vanilla) {
    public static final RenderMaterialState EMPTY = new RenderMaterialState(null, null);

    public static RenderMaterialState of(GltfRenderMaterial material) {
        if (material == null) return EMPTY;
        return new RenderMaterialState(material, material.forShaderPack(false));
    }

    public GltfRenderMaterial material(boolean shaderPackInUse) {
        return shaderPackInUse ? shaderPack : vanilla;
    }
}
