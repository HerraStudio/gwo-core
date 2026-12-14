package com.sgr792.gwo.client;

import static com.sgr792.gwo.client.ClientEvents.*;
import static com.sgr792.gwo.client.ClientActionTiming.*;
import com.sgr792.gwo.client.animation.GunAnimationCommandDispatcher;
import com.sgr792.gwo.client.animation.GunDrawHolsterHandler;
import com.sgr792.gwo.client.animation.GlobalGunAnimationHandler;
import com.sgr792.gwo.client.camera.GunCameraAnimationHandler;
import com.sgr792.gwo.client.camera.GunCameraSystem;
import com.sgr792.gwo.client.camera.GunWeaponStatus;
import com.sgr792.gwo.client.render.warmup.GwoRenderWarmup;
import com.sgr792.gwo.client.render.IrisExtendRT;
import com.sgr792.gwo.client.render.delayed.DelayedRenderTaskHandler;
import com.sgr792.gwo.client.render.fx.FPMuzzleFlashEnvLightingRenderer;
import com.sgr792.gwo.client.render.fx.FabulousDepthTextureHandler;
import com.sgr792.gwo.client.render.fx.FxBudget;
import com.sgr792.gwo.client.render.fx.IrisGunPostRenderer;
import com.sgr792.gwo.client.gui.GunRefitScreen;
import com.sgr792.gwo.client.runtime.RuntimeBonePoseCache;
import com.sgr792.gwo.client.runtime.RuntimeGunClient;
import com.sgr792.gwo.client.runtime.ResetReason;
import com.sgr792.gwo.content.WeaponContentRegistry;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.item.ContentWeaponItem;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.compat.IrisCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import com.sgr792.gwo.GwoMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;

/** Render-frame and hand events; gameplay tick and handoff state stay in ClientEvents. */
@EventBusSubscriber(modid = GwoMod.MOD_ID, value = Dist.CLIENT)
public final class ClientRenderEvents {
    private ClientRenderEvents() {}

    @SubscribeEvent
    public static void prepareCameraAnimation(RenderFrameEvent.Pre event) {

        com.sgr792.gwo.client.camera.CameraAnimationProjection.INSTANCE.beginFrame();
        FxBudget.beginFrame();
        Minecraft minecraft = Minecraft.getInstance();
        com.sgr792.gwo.client.render.fx.FlashlightModuleRenderer.beginFrame();
        if (minecraft.player != null) {
            RuntimeGunClient.INSTANCE.tasks().pollTimedCallbacks();
            RuntimeGunClient.INSTANCE.animations().prepareRenderFrame();
            // Animation clips and their authored sound notetracks run at render-frame
            // precision. The client-tick poll below remains only as a no-render fallback.

                GunAnimationCommandDispatcher.tick();

        }
        if (minecraft.player != null && !minecraft.player.isDeadOrDying()) {
            ItemStack actualMainHand = minecraft.player.getMainHandItem();
            String incomingIdentity = actualMainHand.getItem() instanceof ContentWeaponItem
                    ? GunData.identityId(actualMainHand) : "";
            ResetReason preRenderReset = RUNTIME_RESET_GATE.observe(
                    true, false, incomingIdentity);
            if (preRenderReset != null) {
                // RenderFrame.Pre may be the first live callback after respawn. Vanilla can
                // restore slot 0 at that point, so consume the resulting identity change
                // before publishing draw_first. Otherwise ClientTick.Post resets the task
                // that this frame just started and only the procedural equip rise remains.
                RuntimeGunClient.INSTANCE.reset(preRenderReset);
                if (preRenderReset == ResetReason.WORLD_JOIN) {
                    FIRST_DRAW_TRACKER.clear();
                }
            }
        }
        WEAPON_HANDOFF.observeBeforeRender(minecraft, ClientEvents.GameBus::triggerDrawHolsterAnimation);
        if (minecraft.player == null) {
            GunCameraAnimationHandler.INSTANCE.clear();
            GunWeaponStatus.INSTANCE.clear();
            GunCameraSystem.clear();
            GunCameraSystem.restoreSensitivity();
            return;
        }
        ItemStack gun = minecraft.player.getMainHandItem();
        // The outgoing holster still owns both the visible gun and its native
        // animation clock. Sampling the newly selected gun here binds a second
        // skeleton before the handoff has released the first one.
        if (GunDrawHolsterHandler.INSTANCE.shouldRenderLockedStack()) {
            gun = GunDrawHolsterHandler.INSTANCE.renderLockedStack();
        }
        if (gun.getItem() instanceof ContentWeaponItem) {
            com.sgr792.gwo.client.render.scope.ScopeStencilRenderer.prepareMainTarget(
                    minecraft.getMainRenderTarget());
        }
        GunDefinition definition = gun.getItem() instanceof ContentWeaponItem
                ? WeaponContentRegistry.get(GunData.contentId(gun))
                : null;
        // Camera sampling below publishes the first pose, which can be reused
        // by the hand renderer later in this frame. Publish a pending draw before that
        // first pose snapshot is built; starting draw_first from RenderHandEvent would
        // leave this frame on the cached idle/bind pose and expose a one-frame flash.
        WEAPON_HANDOFF.publishPendingDrawIfReady(
                minecraft, gun, definition, ClientEvents.GameBus::triggerDrawHolsterAnimation);
        GunCameraSystem.tick(definition);
        GunCameraSystem.advanceFrame(System.nanoTime());
        if (minecraft.options.getCameraType().isFirstPerson()) {
            float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            if (com.sgr792.gwo.client.armor.ClientArmorPlateController.rendering()) {
                com.sgr792.gwo.client.armor.ArmorPlateFirstPersonRenderer
                        .sampleFirstPersonCamera(partialTick);
            } else {
                GltfGunRenderer.sampleFirstPersonCamera(gun, partialTick);
            }
        } else {
            GunCameraAnimationHandler.INSTANCE.clear();
            GunWeaponStatus.INSTANCE.clearCameraSample();
        }
        GunCameraSystem.applyShake(GunCameraAnimationHandler.INSTANCE);
        FPMuzzleFlashEnvLightingRenderer.handleProgress(event);
        if (IrisCompat.isShaderPackInUse()) {
            RenderTarget target = minecraft.getMainRenderTarget();
            IrisExtendRT.preFrameCheck(target.width, target.height);
        }

}

    @SubscribeEvent
    public static void finishFrame(RenderFrameEvent.Post event) {

        com.sgr792.gwo.client.render.fx.IrisLaserLayer.composite();
        com.sgr792.gwo.client.render.fx.FlashlightModuleRenderer.compositeAfterShaders();
        com.sgr792.gwo.client.render.scope.ThermalSightRenderer.compositeAfterShaders();
        // Resolve the shared vanilla/Iris optical decorations after the first-person model.
        // The world color remains untouched; the earlier stencil prepass has already kept
        // weapon geometry out of the model-authored ocular.
        GltfGunRenderer.renderScopePost();
        GwoRenderWarmup.tick();
        RuntimeBonePoseCache.nextFrame();
        com.sgr792.gwo.client.render.context.FirstPersonRenderContext.endFrame();
        long frame = RuntimeBonePoseCache.frameIndex();
        com.sgr792.gwo.client.thirdperson.ThirdPersonAnimationLod.endFrame(frame);
        com.sgr792.gwo.client.render.charm.CharmPhysicsManager.endFrame(frame);

}

    @SubscribeEvent
    public static void compositeLaserBeforeGui(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre event) {
        com.sgr792.gwo.client.render.fx.FlashlightModuleRenderer.compositeAfterShaders();
        com.sgr792.gwo.client.render.scope.ThermalSightRenderer.compositeAfterShaders();
        com.sgr792.gwo.client.render.fx.IrisLaserLayer.composite();
    }

    @SubscribeEvent
    public static void runDelayedRenderTasks(RenderLevelStageEvent event) {

        FabulousDepthTextureHandler.update(event);
        com.sgr792.gwo.client.render.fx.FlashlightModuleRenderer.onRenderStage(event);
        DelayedRenderTaskHandler.onRenderLevel(event);
        com.sgr792.gwo.client.render.entity.SniperSmokeRibbon.render(event);

}

    @SubscribeEvent
    public static void applyCameraAnimation(ViewportEvent.ComputeCameraAngles event) {
        float yaw = event.getYaw();
        float pitch = event.getPitch();
        float roll = event.getRoll();
        GunCameraAnimationHandler.INSTANCE.apply(event);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.getCameraType().isFirstPerson()
                && GunWeaponStatus.INSTANCE.isHoldingGun()
                && !com.sgr792.gwo.client.armor.ClientArmorPlateController.rendering()) {
            com.sgr792.gwo.client.camera.CameraAnimationProjection.INSTANCE.capture(
                    yaw, pitch, roll, event.getYaw(), event.getPitch(), event.getRoll());
        }
        GunCameraAnimationHandler.INSTANCE.clear();
    }

    @SubscribeEvent
    public static void hideCrosshairWhileAiming(RenderGuiLayerEvent.Pre event) {
        if (!VanillaGuiLayers.CROSSHAIR.equals(event.getName())) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui) return;
        ItemStack gun = minecraft.player.getMainHandItem();
        if (gun.getItem() instanceof ContentWeaponItem && GunData.contentId(gun) != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void renderGunFirstPerson(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.isDeadOrDying()) {
            if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                    && (com.sgr792.gwo.client.armor.ClientArmorPlateController.rendering()
                    || ClientEvents.GameBus.isGwoGun(event.getItemStack())
                    || ClientEvents.GameBus.isGwoGun(minecraft.player.getMainHandItem()))) {
                event.setCanceled(true);
            }
            return;
        }
        if (com.sgr792.gwo.client.armor.ClientArmorPlateController.rendering()) {
            event.setCanceled(true);
            if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
                com.sgr792.gwo.client.armor.ArmorPlateFirstPersonRenderer.renderCameraSpace(
                        event.getMultiBufferSource(), event.getPackedLight(), event.getPartialTick());
            }
            return;
        }
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return;
        }
        if (minecraft.screen instanceof GunRefitScreen) {
            event.setCanceled(true);
            return;
        }
        ItemStack actualMainHand = minecraft.player == null
                ? ItemStack.EMPTY : minecraft.player.getMainHandItem();
        ItemStack stack = event.getItemStack();
        boolean actualIsGwo = ClientEvents.GameBus.isGwoGun(actualMainHand);
        boolean renderedIsGwo = ClientEvents.GameBus.isGwoGun(stack);
        if (GunRenderHandoffPolicy.shouldSuppressCachedEmptyHand(actualIsGwo, stack.isEmpty())) {
            // Inventory.setItem has already committed the new GWO gun, while vanilla's
            // ItemInHandRenderer still owns the previously empty hand for this render frame.
            // Rendering that cached hand exposes one vanilla-arm frame only on first pickup.
            GwoRenderWarmup.requestCurrentGun(actualMainHand);
            event.setCanceled(true);
            return;
        }
        if (GunRenderHandoffPolicy.shouldSuppressStaleOutgoingGwo(actualIsGwo, renderedIsGwo)) {
            // The deferred holster has committed the vanilla/empty-hand selection, but
            // ItemInHandRenderer may still submit its cached outgoing GWO stack while it
            // lowers that item. Letting vanilla draw it produces the bottom-right flash.
            GlobalGunAnimationHandler.INSTANCE.resetWeaponSway();
            event.setCanceled(true);
            return;
        }
        if (!actualIsGwo) {
            GlobalGunAnimationHandler.INSTANCE.resetWeaponSway();
            return;
        }
        if (!renderedIsGwo) {
            // A non-GWO item owns this render event. Never replace or cancel it merely
            // because an earlier GWO transition was still active.
            return;
        }
        boolean sameGunIdentity = GunData.identityId(actualMainHand)
                .equals(GunData.identityId(stack));
        if (GunRenderHandoffPolicy.shouldUseActualGwoStack(
                actualIsGwo, renderedIsGwo, sameGunIdentity,
                GunDrawHolsterHandler.INSTANCE.shouldRenderLockedStack())) {
            // At a completed GWO -> GWO handoff ItemInHandRenderer still submits its cached
            // outgoing stack for several equip frames. Only use the committed target after
            // the outgoing authored holster has released render ownership. While that lock
            // is active the event stack is deliberately the old gun, matching the same
            // retained-item ownership used by the vanilla hand renderer.
            stack = actualMainHand;
        }
        boolean warmupReady = GwoRenderWarmup.allowFirstPersonRender(stack);
        if (!warmupReady) {
            event.setCanceled(true);
            return;
        }
        GunDefinition definition = WeaponContentRegistry.get(GunData.contentId(stack));
        WEAPON_HANDOFF.publishPendingDraw(
                stack, definition, ClientEvents.GameBus::triggerDrawHolsterAnimation);
        if (GunDrawHolsterHandler.INSTANCE.hasPendingDraw()) {
            event.setCanceled(true);
            return;
        }
        event.setCanceled(true);
        GlobalGunAnimationHandler.INSTANCE.update(event.getPartialTick(),
                Minecraft.getInstance().player, definition, GunData.identityId(stack));
        if (IrisCompat.isShaderPackInUse() && !IrisCompat.isRenderingShadowPass()) {
            net.minecraft.client.renderer.ShaderInstance shader =
                    net.minecraft.client.renderer.GameRenderer.getRendertypeEntityCutoutShader();
            if (shader != null) {
                shader.apply();
                IrisExtendRT.ensureMuzzleAttachment();
                shader.clear();
            }
            IrisGunPostRenderer.markFirstPersonGunRendered();
        }
        PoseStack firstPersonPoseStack = new PoseStack();
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().set(firstPersonPoseStack.last().pose());
        RenderSystem.applyModelViewMatrix();
        try {
            GUN_RENDERER.renderFirstPersonCameraSpace(stack, firstPersonPoseStack, event.getMultiBufferSource(),
                    event.getPackedLight(), net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                    event.getPartialTick());
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

}
