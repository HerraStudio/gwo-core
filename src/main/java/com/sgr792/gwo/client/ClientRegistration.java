package com.sgr792.gwo.client;

import com.sgr792.gwo.GwoMod;
import com.sgr792.gwo.client.hud.GunHudEventHandler;
import com.sgr792.gwo.client.input.ClientInputEventHandler;
import com.sgr792.gwo.client.resource.ClientResourceReloadHandler;
import com.sgr792.gwo.client.camera.ScopeFovTransition;
import com.sgr792.gwo.client.render.gpu.GwoShaders;
import com.sgr792.gwo.client.render.entity.BulletRenderer;
import com.sgr792.gwo.client.render.entity.MovingTargetRenderer;
import com.sgr792.gwo.client.render.fx.FPMuzzleFlashEnvLightingRenderer;
import com.sgr792.gwo.client.render.fx.FabulousMergeDepthShader;
import com.sgr792.gwo.client.render.fx.BulletDecalManager;
import com.sgr792.gwo.client.render.fx.IrisGunPostRenderer;
import com.sgr792.gwo.client.render.fx.IrisGunPostShader;
import com.sgr792.gwo.client.render.fx.LaserEffectRenderer;
import com.sgr792.gwo.client.render.fx.MuzzleFlashEnvShader;
import com.sgr792.gwo.client.thirdperson.StowedGunLayer;
import com.sgr792.gwo.entity.ModEntities;
import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.item.ContentWeaponItem;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Client resource, renderer and HUD registration; no gameplay event state. */
final class ClientRegistration {
    private ClientRegistration() {
    }

    public static void register(net.neoforged.bus.api.IEventBus modBus, GltfGunRenderer renderer,
                         ScopeFovTransition scopeFov, Runnable resetManifest) {
        ClientPayloadHandlers.register();
        modBus.addListener(ClientInputEventHandler::registerKeys);
        modBus.addListener(WorkbenchTypography::registerResources);
        modBus.addListener((RegisterClientExtensionsEvent event) -> registerClientExtensions(event, renderer));
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                ClientResourceReloadHandler.register(event, scopeFov, resetManifest));
        modBus.addListener((RegisterShadersEvent event) -> {
            try {
                registerShaders(event);
            } catch (java.io.IOException exception) {
                throw new java.io.UncheckedIOException(exception);
            }
        });
        modBus.addListener(ClientRegistration::registerEntityRenderers);
        modBus.addListener(MovingTargetRenderer::registerModel);
        modBus.addListener(com.sgr792.gwo.client.render.entity.TrainingDummyRenderer::registerModels);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) -> e.register(com.sgr792.gwo.workbench.WorkbenchRegistration.MENU.get(), WorkbenchScreen::new));
        modBus.addListener(ClientRegistration::registerPlayerLayers);
        modBus.addListener((RegisterGuiLayersEvent event) -> registerHud(event, renderer));
    }

    public static void registerClientExtensions(RegisterClientExtensionsEvent event, GltfGunRenderer renderer) {
        LaserEffectRenderer.init();
        com.sgr792.gwo.client.render.fx.FlashlightModuleRenderer.init();
        BulletDecalManager.init();
        FPMuzzleFlashEnvLightingRenderer.init();
        IrisGunPostRenderer.init();
        RenderSystem.recordRenderCall(() -> {
            MuzzleFlashEnvShader.init();
            FabulousMergeDepthShader.init();
            IrisGunPostShader.init();
        });
        IClientItemExtensions weaponExtensions = new IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return renderer;
            }

            @Override
            public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(
                    net.minecraft.world.entity.LivingEntity entity,
                    net.minecraft.world.InteractionHand hand, ItemStack stack) {
                if (hand == net.minecraft.world.InteractionHand.OFF_HAND
                        && StowedGunLayer.isStowedOffhand(entity, stack)) {
                    return net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
                }
                return null;
            }

            @Override
            public boolean applyForgeHandTransform(PoseStack poseStack, LocalPlayer player, HumanoidArm arm,
                                                   ItemStack itemInHand, float partialTick,
                                                   float equipProcess, float swingProcess) {
                if (itemInHand.getItem() instanceof ContentWeaponItem && GunData.contentId(itemInHand) != null) {
                    return true;
                }
                return false;
            }
        };
        java.util.List<net.minecraft.world.item.Item> renderedItems = new java.util.ArrayList<>();
        GwoMod.GUN_CATEGORY_ITEMS.values().forEach(item -> renderedItems.add(item.get()));
        renderedItems.add(GwoMod.TRANSFORMING_GUN.get());
        renderedItems.add(GwoMod.MELEE_WEAPON.get());
        renderedItems.add(GwoMod.ATTACHMENT.get());
        event.registerItem(weaponExtensions, renderedItems.toArray(net.minecraft.world.item.Item[]::new));
    }

    public static void registerShaders(RegisterShadersEvent event) throws java.io.IOException {
        com.sgr792.gwo.client.render.fx.FlashlightModuleRenderer.reloadShaders();
        GwoShaders.register(event);
    }

    public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.BULLET.get(), BulletRenderer::new);
        event.registerBlockEntityRenderer(com.sgr792.gwo.workbench.WorkbenchRegistration.ENTITY.get(), com.sgr792.gwo.client.render.WorkbenchRenderer::new);
        event.registerBlockEntityRenderer(com.sgr792.gwo.entity.target.TargetRegistration.ENTITY.get(), com.sgr792.gwo.client.render.TargetBlockRenderer::new);
        event.registerEntityRenderer(ModEntities.TRAINING_DUMMY.get(), com.sgr792.gwo.client.render.entity.TrainingDummyRenderer::new);
        event.registerEntityRenderer(ModEntities.MOVING_TARGET.get(), MovingTargetRenderer::new);
        event.registerEntityRenderer(ModEntities.STRAW_TARGET_CART.get(), MovingTargetRenderer::new);
        event.registerEntityRenderer(ModEntities.TRAINING_TARGET.get(), com.sgr792.gwo.client.render.entity.TrainingTargetRenderer::new);
    }

    public static void registerPlayerLayers(EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.client.resources.PlayerSkin.Model skin : event.getSkins()) {
            net.minecraft.client.renderer.entity.player.PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new StowedGunLayer(renderer));
            }
        }
    }

    public static void registerHud(RegisterGuiLayersEvent event, GltfGunRenderer renderer) {
        GunHudEventHandler.register(event, renderer,
                ClientInputEventHandler.cycleModeKey(), ClientInputEventHandler.tacticalStanceKey());
    }
}
