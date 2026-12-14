package com.sgr792.gwo.network;

import com.sgr792.gwo.armor.ArmorPlateSystem;
import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.content.WeaponContentRegistry;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.HybridSightState;
import com.sgr792.gwo.modular.TacticalStanceEligibility;
import com.sgr792.gwo.movement.ServerSuperSprintSystem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.sgr792.gwo.network.ModPayloads.*;
import static com.sgr792.gwo.network.ServerPayloadSupport.*;
import static com.sgr792.gwo.network.ServerFirePayloadHandler.serverAiming;

/** Server equipment requests: armor insertion, laser, sights, stance and sprint. */
final class ServerEquipmentPayloadHandler {
    private static final Map<UUID, ArmorPlateSession> ARMOR_PLATE_SESSIONS = new HashMap<>();

    private ServerEquipmentPayloadHandler() {}

    static void handleArmorPlateAction(ArmorPlateActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !verified(player)) return;
            long now = System.currentTimeMillis();
            boolean accepted = false;
            synchronized (ARMOR_PLATE_SESSIONS) {
                ArmorPlateSession session = ARMOR_PLATE_SESSIONS.get(player.getUUID());
                if (payload.operation() == ArmorPlateActionPayload.START) {
                    accepted = ArmorPlateSystem.canInsert(player);
                    if (accepted) {
                        ARMOR_PLATE_SESSIONS.put(player.getUUID(),
                                new ArmorPlateSession(payload.sequence(), now, 0L, 0));
                    }
                } else if (payload.operation() == ArmorPlateActionPayload.COMMIT) {
                    if (session != null && payload.sequence() == session.sequence()) {
                        long minimum = session.commits() == 0 ? 850L : 550L;
                        long reference = session.commits() == 0 ? session.startedAtMs() : session.lastCommitMs();
                        accepted = now - reference >= minimum && ArmorPlateSystem.insertOne(player);
                        if (accepted) {
                            ARMOR_PLATE_SESSIONS.put(player.getUUID(), new ArmorPlateSession(
                                    session.sequence(), session.startedAtMs(), now, session.commits() + 1));
                        }
                    }
                } else if (payload.operation() == ArmorPlateActionPayload.STOP) {
                    accepted = session != null && payload.sequence() == session.sequence();
                    ARMOR_PLATE_SESSIONS.remove(player.getUUID());
                } else if (payload.operation() == ArmorPlateActionPayload.REMOVE) {
                    ARMOR_PLATE_SESSIONS.remove(player.getUUID());
                    accepted = ArmorPlateSystem.removeOne(player);
                }
            }
            PacketDistributor.sendToPlayer(player, new ArmorPlateStatePayload(
                    payload.sequence(), payload.operation(), ArmorPlateSystem.points(player), accepted));
        });
    }

    static void sendArmorPlateState(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new ArmorPlateStatePayload(
                0L, ArmorPlateActionPayload.SYNC, ArmorPlateSystem.points(player), true));
    }

    static void handleLaserToggle(LaserTogglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !verified(player)) return;
            ItemStack gun = mainHandGun(player, payload.identityId());
            if (gun.isEmpty()) return;
            GunData.setLaserEnabled(gun, payload.enabled());
        });
    }

    static void handleSuperSprint(SuperSprintPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !verified(player)) return;
            ServerSuperSprintSystem.request(player, payload.identityId(), payload.active());
        });
    }

    static void handleHybridSightToggle(HybridSightTogglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !verified(player)) return;
            if (!acceptServerRequest(player, "hybrid_sight", payload.identityId(), payload.requestId())) {
                sendHybridSightResult(player, payload, false, findGun(player, payload.identityId()));
                return;
            }
            ItemStack gun = mainHandGun(player, payload.identityId());
            GunDefinition definition = gun.isEmpty() ? null : WeaponContentRegistry.get(GunData.contentId(gun));
            HybridSightState.ActiveSight active = HybridSightState.active(gun, definition);
            boolean accepted = active != null && serverAiming(player, payload.identityId());
            if (accepted) {
                HybridSightState.setMagnifierEnabled(gun, active, payload.enabled());
            }
            sendHybridSightResult(player, payload, accepted, gun);
        });
    }

    static void handleTacticalStanceToggle(TacticalStanceTogglePayload payload,
                                                    IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !verified(player)) return;
            if (!acceptServerRequest(player, "tactical_stance", payload.identityId(), payload.requestId())) {
                sendTacticalStanceResult(player, payload, false, findGun(player, payload.identityId()));
                return;
            }
            ItemStack gun = mainHandGun(player, payload.identityId());
            GunDefinition definition = gun.isEmpty() ? null : WeaponContentRegistry.get(GunData.contentId(gun));
            boolean accepted = !gun.isEmpty()
                    && serverAiming(player, payload.identityId())
                    && TacticalStanceEligibility.evaluate(gun, definition).allowed();
            if (accepted) {
                GunData.setTacticalStanceEnabled(gun, payload.enabled());
            }
            sendTacticalStanceResult(player, payload, accepted, gun);
        });
    }

    static void sendHybridSightResult(ServerPlayer player, HybridSightTogglePayload request,
                                              boolean accepted, ItemStack gun) {
        GunDefinition definition = gun == null || gun.isEmpty()
                ? null : WeaponContentRegistry.get(GunData.contentId(gun));
        HybridSightState.ActiveSight active = HybridSightState.active(gun, definition);
        boolean enabled = active != null && HybridSightState.magnifierEnabled(gun, active);
        PacketDistributor.sendToPlayer(player, new HybridSightToggleResponsePayload(
                request.identityId(), request.requestId(), enabled, accepted));
    }

    static void sendTacticalStanceResult(ServerPlayer player, TacticalStanceTogglePayload request,
                                                 boolean accepted, ItemStack gun) {
        boolean enabled = gun != null && !gun.isEmpty() && GunData.tacticalStanceEnabled(gun);
        PacketDistributor.sendToPlayer(player, new TacticalStanceToggleResponsePayload(
                request.identityId(), request.requestId(), enabled, accepted));
    }

    private record ArmorPlateSession(long sequence, long startedAtMs, long lastCommitMs, int commits) {}

    static void removePlayer(UUID playerId) {
        ARMOR_PLATE_SESSIONS.remove(playerId);
    }

    static void clear() {
        ARMOR_PLATE_SESSIONS.clear();
    }
}
