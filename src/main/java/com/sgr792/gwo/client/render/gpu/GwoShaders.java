package com.sgr792.gwo.client.render.gpu;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.sgr792.gwo.GwoMod;
import java.io.IOException;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

public final class GwoShaders {
    private static ShaderInstance entityCutoutBoneUbo;
    private static ShaderInstance hudWeaponSilhouette;
    private static ShaderInstance laserLayer;
    private static ShaderInstance thermalMask;
    private static ShaderInstance thermalLens;

    public static ShaderInstance thermalMask() { return thermalMask; }
    public static ShaderInstance thermalLens() { return thermalLens; }

    private GwoShaders() {}

    public static void register(RegisterShadersEvent event) throws IOException {
        // A content pack can be absent or removed during resource reload.
        // Clear references owned by the previous resource generation before checking availability.
        entityCutoutBoneUbo = null;
        hudWeaponSilhouette = null;
        laserLayer = null;
        thermalMask = null;
        thermalLens = null;
        for (String name : java.util.List.of("laser_layer", "entity_cutout_bone_ubo", "hud_weapon_silhouette")) {
            var id = ResourceLocation.fromNamespaceAndPath(GwoMod.MOD_ID, "shaders/core/" + name + ".json");
            if (event.getResourceProvider().getResource(id).isEmpty()) {
                com.mojang.logging.LogUtils.getLogger().warn(
                        "GWO client shaders unavailable (missing {}); install the matching default content pack to enable weapon rendering", id);
                return;
            }
        }
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(GwoMod.MOD_ID, "thermal_mask"),
                        DefaultVertexFormat.NEW_ENTITY), shader -> thermalMask = shader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(GwoMod.MOD_ID, "thermal_lens"),
                        DefaultVertexFormat.POSITION_TEX), shader -> thermalLens = shader);
        event.registerShader(new com.sgr792.gwo.client.render.fx.LaserLayerShader(event.getResourceProvider()),
                shader -> laserLayer = shader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(GwoMod.MOD_ID, "entity_cutout_bone_ubo"),
                        DefaultVertexFormat.NEW_ENTITY),
                shader -> entityCutoutBoneUbo = shader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(GwoMod.MOD_ID, "hud_weapon_silhouette"),
                        DefaultVertexFormat.POSITION_TEX),
                shader -> hudWeaponSilhouette = shader);
    }

    public static ShaderInstance entityCutoutBoneUbo() {
        return entityCutoutBoneUbo;
    }

    public static ShaderInstance hudWeaponSilhouette() {
        return hudWeaponSilhouette;
    }

    public static ShaderInstance laserLayer() { return laserLayer; }


    public static boolean ready() {
        return entityCutoutBoneUbo != null;
    }
}
