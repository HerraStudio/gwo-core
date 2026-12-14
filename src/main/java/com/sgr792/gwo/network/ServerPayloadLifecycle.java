package com.sgr792.gwo.network;

import com.sgr792.gwo.GwoMod;
import com.sgr792.gwo.content.GunCooldowns;
import com.sgr792.gwo.melee.ServerMeleeSystem;
import com.sgr792.gwo.movement.ServerSuperSprintSystem;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Each handler owns and clears its own state; lifecycle events have one coordination point. */
@EventBusSubscriber(modid = GwoMod.MOD_ID)
public final class ServerPayloadLifecycle {
    private ServerPayloadLifecycle() {}

    @SubscribeEvent
    public static void syncContent(net.neoforged.neoforge.event.OnDatapackSyncEvent event) {
        var player = event.getPlayer();
        ModPayloads.recheckContent(player == null ? event.getPlayerList().getPlayers() : java.util.List.of(player));
    }

    @SubscribeEvent
    public static void playerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        var playerId = event.getEntity().getUUID();
        GunCooldowns.removePlayer(playerId);
        ServerFirePreparation.removePlayer(playerId);
        ServerFirePayloadHandler.removePlayer(playerId);
        ServerMeleeSystem.removePlayer(playerId);
        if (event.getEntity() instanceof ServerPlayer player) {
            ServerSuperSprintSystem.removePlayer(player);
        }
        ServerPayloadSupport.removePlayer(playerId);
        ServerActionPayloadHandler.removePlayer(playerId);
        ServerEquipmentPayloadHandler.removePlayer(playerId);
    }

    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        GunCooldowns.clear();
        ServerFirePreparation.clear();
        ServerFirePayloadHandler.clear();
        ServerMeleeSystem.clear();
        ServerSuperSprintSystem.clear(event.getServer());
        ServerPayloadSupport.clear();
        ServerActionPayloadHandler.clear();
        ServerEquipmentPayloadHandler.clear();
    }
}
