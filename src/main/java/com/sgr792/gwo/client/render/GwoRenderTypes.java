package com.sgr792.gwo.client.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

public final class GwoRenderTypes {
    public static final RenderType WEAPON_HEAT_SMOKE = heatParticle("smoke", "heat_smoke.png");
    private static RenderType heatParticle(String name, String texture) {
        return RenderType.create("gwo_heat_"+name, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                VertexFormat.Mode.QUADS,8192,false,true,RenderType.CompositeState.builder()
                .setShaderState(new RenderStateShard.ShaderStateShard(com.sgr792.gwo.client.render.gpu.GwoShaders::laserLayer))
                .setTextureState(new RenderStateShard.TextureStateShard(ResourceLocation.fromNamespaceAndPath("gwo","textures/effects/"+texture),true,false))
                .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                .setCullState(RenderStateShard.NO_CULL).setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    }
    public static final RenderType ENERGY_PULSE = RenderType.create("gwo_energy_pulse",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 2048, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(AdditiveState.TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    private static final Function<ResourceLocation, RenderType> MUZZLE_FLASH = Util.memoize(texture ->
            RenderType.create("gwo_muzzle_flash", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 256, true, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RenderStateShard.POSITION_COLOR_TEX_LIGHTMAP_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                            .createCompositeState(false)));
    private static final Function<ResourceLocation, RenderType> MUZZLE_SMOKE = Util.memoize(texture ->
            RenderType.create("gwo_muzzle_smoke", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 2048, false, true,
                    RenderType.CompositeState.builder()
                            // Vanilla's 0.1 alpha cutoff erases the faded/cross-faded smoke tiles.
                            // Reuse the coverage-preserving layer already used by heat smoke.
                            .setShaderState(new RenderStateShard.ShaderStateShard(
                                    com.sgr792.gwo.client.render.gpu.GwoShaders::laserLayer))
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, true, false))
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false)));
    private static final Function<ResourceLocation, RenderType> MUZZLE_FLASH_ADDITIVE = Util.memoize(texture ->
            RenderType.create("gwo_muzzle_flash_additive", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 512, true, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RenderStateShard.POSITION_COLOR_TEX_LIGHTMAP_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setTransparencyState(AdditiveState.TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)));
    private static final Function<ResourceLocation, RenderType> LASER = Util.memoize(texture ->
            RenderType.create("gwo_laser", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 512, true, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(LaserState.SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setTransparencyState(LaserState.ADDITIVE_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)));
    private static final Function<ResourceLocation, RenderType> LASER_CAP = Util.memoize(texture ->
            RenderType.create("gwo_laser_cap", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.TRIANGLES, 1024, true, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(LaserState.SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setTransparencyState(LaserState.ADDITIVE_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)));
    private static final Function<ResourceLocation, RenderType> SCOPE_LASER_OVERLAY = Util.memoize(texture ->
            RenderType.create("gwo_scope_laser_overlay", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 512, true, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(LaserState.SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setTransparencyState(LaserState.ADDITIVE_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)));
    private static final Function<ResourceLocation, RenderType> SCOPE_LASER_CAP_OVERLAY = Util.memoize(texture ->
            RenderType.create("gwo_scope_laser_cap_overlay", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.TRIANGLES, 1024, true, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(LaserState.SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setTransparencyState(LaserState.ADDITIVE_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)));
    private static final Function<ResourceLocation, RenderType> BULLET_DECAL = Util.memoize(texture ->
            RenderType.create("gwo_bullet_decal", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 2048, true, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RenderStateShard.POSITION_COLOR_TEX_LIGHTMAP_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> WORKBENCH_EMISSIVE = Util.memoize(texture ->
            RenderType.create("gwo_workbench_emissive_mask", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 1536, false, false,
                    RenderType.CompositeState.builder()
                            .setShaderState(RenderStateShard.RENDERTYPE_EYES_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)));

    public static RenderType getWorkbenchEmissiveMask(ResourceLocation texture) {
        return WORKBENCH_EMISSIVE.apply(texture);
    }

    private GwoRenderTypes() {
    }

    public static RenderType getMuzzleFlash(ResourceLocation texture) {
        return MUZZLE_FLASH.apply(texture);
    }

    public static RenderType getMuzzleSmoke(ResourceLocation texture) {
        return MUZZLE_SMOKE.apply(texture);
    }

    public static RenderType getMuzzleFlashAdditive(ResourceLocation texture) {
        return MUZZLE_FLASH_ADDITIVE.apply(texture);
    }

    public static RenderType getLaser(ResourceLocation texture) {
        return LASER.apply(texture);
    }

    public static RenderType getLaserCap(ResourceLocation texture) {
        return LASER_CAP.apply(texture);
    }

    public static RenderType getScopeLaserOverlay(ResourceLocation texture) {
        return SCOPE_LASER_OVERLAY.apply(texture);
    }

    public static RenderType getScopeLaserCapOverlay(ResourceLocation texture) {
        return SCOPE_LASER_CAP_OVERLAY.apply(texture);
    }

    public static RenderType getBulletDecal(ResourceLocation texture) {
        return BULLET_DECAL.apply(texture);
    }

    private static final class LaserState extends RenderStateShard {
        private static final ShaderStateShard SHADER = new ShaderStateShard(() ->
                com.sgr792.gwo.client.render.fx.IrisLaserLayer.capturing()
                        ? com.sgr792.gwo.client.render.gpu.GwoShaders.laserLayer()
                        : net.minecraft.client.renderer.GameRenderer.getPositionColorTexLightmapShader());
        private static final TransparencyStateShard ADDITIVE_TRANSPARENCY = new TransparencyStateShard(
                "gwo_laser_additive", () -> {
                    RenderSystem.enableBlend();
                    if (com.sgr792.gwo.client.render.fx.IrisLaserLayer.capturing()) {
                        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                        return;
                    }
                    RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                            GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE,
                            GlStateManager.DestFactor.ZERO);
                }, () -> {
                    RenderSystem.disableBlend();
                    RenderSystem.defaultBlendFunc();
                });

        private LaserState() {
            super("gwo_laser_state", () -> { }, () -> { });
        }
    }

    private static final class AdditiveState extends RenderStateShard {
        private static final TransparencyStateShard TRANSPARENCY = new TransparencyStateShard(
                "gwo_muzzle_additive", () -> {
                    RenderSystem.enableBlend();
                    RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                            GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE,
                            GlStateManager.DestFactor.ZERO);
                }, () -> {
                    RenderSystem.disableBlend();
                    RenderSystem.defaultBlendFunc();
                });

        private AdditiveState() {
            super("gwo_muzzle_additive_state", () -> { }, () -> { });
        }
    }
}
