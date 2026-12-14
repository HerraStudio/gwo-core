package com.sgr792.gwo.client;

import com.sgr792.gwo.client.thirdperson.ThirdPersonGunPoseStates;
import com.sgr792.gwo.client.thirdperson.ThirdPersonAnimationLod;
import com.sgr792.gwo.client.render.fx.muzzleFlash.MuzzleEffectResolver;
import com.sgr792.gwo.client.render.fx.muzzleFlash.ThirdPersonMuzzleFlashRenderer;
import com.sgr792.gwo.client.render.entity.FirstPersonTracerSnapshotManager;
import com.sgr792.gwo.content.WeaponContentRegistry;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.ContentWeaponItem;
import com.sgr792.gwo.item.GunData;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class ClientThirdPersonShotHandler {
    private static final Map<Integer, RemoteAimState> REMOTE_AIMING = new HashMap<>();
    private static final RemoteShotEventGate REMOTE_SHOTS = new RemoteShotEventGate();

    private ClientThirdPersonShotHandler() {
    }

    public static void tickRemotePlayers() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) return;
        for (Player player : minecraft.level.players()) {
            if (player == minecraft.player) continue;
            tickRemotePlayer(player);
        }
    }

    public static void clearRemoteStates() {
        com.sgr792.gwo.client.render.fx.WeaponHeatEffects.clear();
        REMOTE_AIMING.clear();
        REMOTE_SHOTS.clear();
        ThirdPersonGunPoseStates.clear();
        ThirdPersonAnimationLod.clear();
        ThirdPersonMuzzleFlashRenderer.clear();
        FirstPersonTracerSnapshotManager.clear();
    }

    public static void removeRemotePlayer(Player player) {
        if (player == null) return;
        REMOTE_AIMING.remove(player.getId());
        REMOTE_SHOTS.remove(player.getId());
        ItemStack stack = player.getMainHandItem();
        String identityId = stack == null || stack.isEmpty() ? "" : GunData.identityId(stack);
        ThirdPersonGunPoseStates.clear(player);
        ThirdPersonAnimationLod.clearOwner(player.getUUID());
        ThirdPersonMuzzleFlashRenderer.clearIdentity(player.getUUID(), identityId);
    }

    public static void markRemoteAiming(int entityId, String identityId, boolean aiming) {
        if (identityId == null || identityId.isBlank()) {
            REMOTE_AIMING.remove(entityId);
            return;
        }
        REMOTE_AIMING.put(entityId, new RemoteAimState(identityId, aiming, System.currentTimeMillis()));
    }

    public static void markRemoteShot(int entityId, String identityId, long fireEventId,
                                      Vec3 shotDirection, Vec3 shotEndpoint,
                                      boolean tracerVisible,
                                      boolean enabled, boolean flameEnabled, boolean smokeEnabled) {
        markRemoteShot(entityId, identityId, fireEventId, shotDirection, shotEndpoint, tracerVisible,
                enabled, flameEnabled, smokeEnabled, com.sgr792.gwo.item.WeaponHand.SINGLE);
    }

    public static void markRemoteShot(int entityId, String identityId, long fireEventId,
                                      Vec3 shotDirection, Vec3 shotEndpoint, boolean tracerVisible,
                                      boolean enabled, boolean flameEnabled, boolean smokeEnabled,
                                      com.sgr792.gwo.item.WeaponHand hand) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        Entity entity = minecraft.level.getEntity(entityId);
        if (!(entity instanceof Player player)) return;
        com.sgr792.gwo.client.render.entity.SniperSmokeRibbon.confirmShot(player, identityId, fireEventId, shotDirection, tracerVisible);
        if (player == minecraft.player) {
            FirstPersonTracerSnapshotManager.confirm(fireEventId, tracerVisible);
            if (minecraft.options.getCameraType().isFirstPerson()) {
                return;
            } else {
                ItemStack localStack = player.getMainHandItem();
                GunDefinition localDefinition = WeaponContentRegistry.get(GunData.contentId(localStack));
                GunDefinition.MuzzleEffectSettings base = MuzzleEffectResolver.effectiveSettings(localStack, localDefinition);
                GunDefinition.MuzzleEffectSettings settings = base == null
                        ? new GunDefinition.MuzzleEffectSettings(enabled, flameEnabled, smokeEnabled,
                        4, 3, 0.075F, 0.028F, 0.018F, 2.0F, 2.0F, 1.0F, 0.9F, 1.0F)
                        : base.withVisibility(enabled, flameEnabled, smokeEnabled);
                ThirdPersonMuzzleFlashRenderer.markRemoteShot(player.getUUID(), entityId, identityId,
                        fireEventId, shotDirection, shotEndpoint, false, settings, hand);
            }
            return;
        }
        tickRemotePlayer(player);
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof ContentWeaponItem) || GunData.contentId(stack) == null) return;
        if (!GunData.identityId(stack).equals(identityId)
                || !REMOTE_SHOTS.accept(entityId, identityId, fireEventId)) return;
        GunDefinition definition = WeaponContentRegistry.get(GunData.contentId(stack));
        com.sgr792.gwo.client.render.fx.WeaponHeatEffects.shot(player.getUUID(), stack, definition, fireEventId);
        ThirdPersonGunPoseStates.markRemoteShot(player, stack, definition, identityId);
        GunDefinition.MuzzleEffectSettings base = MuzzleEffectResolver.effectiveSettings(stack, definition);
        GunDefinition.MuzzleEffectSettings settings = base == null
                ? new GunDefinition.MuzzleEffectSettings(enabled, flameEnabled, smokeEnabled,
                        4, 3, 0.075F, 0.028F, 0.018F, 2.0F, 2.0F, 1.0F, 0.9F, 1.0F)
                : base.withVisibility(enabled, flameEnabled, smokeEnabled);
        ThirdPersonMuzzleFlashRenderer.markRemoteShot(player.getUUID(), entityId, identityId, fireEventId,
                shotDirection, shotEndpoint, false, settings, hand);
    }

    private static void tickRemotePlayer(Player player) {
        ItemStack stack = player.getMainHandItem();
        GunDefinition definition = stack.getItem() instanceof ContentWeaponItem && GunData.contentId(stack) != null
                ? WeaponContentRegistry.get(GunData.contentId(stack))
                : null;
        boolean aiming = remoteAiming(player, stack);
        ThirdPersonGunPoseStates.tickRemote(player, stack, definition, aiming);
    }

    private static boolean remoteAiming(Player player, ItemStack stack) {
        RemoteAimState state = REMOTE_AIMING.get(player.getId());
        if (state == null) return false;
        if (System.currentTimeMillis() - state.updatedAtMs() > 1_000L) {
            REMOTE_AIMING.remove(player.getId());
            return false;
        }
        if (stack == null || stack.isEmpty() || !state.identityId().equals(GunData.identityId(stack))) {
            return false;
        }
        return state.aiming();
    }

    private record RemoteAimState(String identityId, boolean aiming, long updatedAtMs) {}
}
