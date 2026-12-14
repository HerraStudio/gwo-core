package com.sgr792.gwo.network;

import com.sgr792.gwo.GwoMod;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.content.WeaponContentRegistry;
import com.sgr792.gwo.item.GunData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** One bounded preparation/first-shot slot per player. Only the server chooses its deadline. */
@EventBusSubscriber(modid = GwoMod.MOD_ID)
public final class ServerFirePreparation {
    private static final Map<UUID, Cycle> CYCLES = new HashMap<>();
    private ServerFirePreparation() {}
    private static long now() { return System.nanoTime() / 1_000_000L; }

    static boolean gated(GunDefinition definition) {
        var action = definition == null ? null : definition.animationMachine().action("fire");
        return action != null && !"presentation".equals(action.preFireMode());
    }

    static void begin(ServerPlayer player, String identity) {
        ItemStack gun = player.getMainHandItem();
        if (!valid(player, identity) || GunData.ammo(gun) <= 0) return;
        GunDefinition definition = WeaponContentRegistry.get(GunData.contentId(gun));
        if (!gated(definition)) return;
        Cycle previous = CYCLES.get(player.getUUID());
        if (previous != null && previous.identity.equals(identity)
                && (!previous.clock.committed() || previous.pending != null)) return;
        var action = definition.animationMachine().action("fire");
        long delay = action.firstShotDelayMs();
        if (delay < 0) {
            var channel = definition.animationController().channel("fire_pre");
            // Missing timing cannot silently turn a gated weapon into instant fire.
            if (channel == null) return;
            delay = Math.round(channel.duration() / Math.max(0.001F, channel.speed()) * 1000);
        }
        CYCLES.put(player.getUUID(), new Cycle(identity,
                new FirePreparationClock(now(), delay, "per_trigger".equals(action.preFireMode()))));
    }

    /** True means this request was deferred or rejected and must not execute elsewhere. */
    static boolean intercept(ServerPlayer player, ModPayloads.FirePayload payload, GunDefinition definition) {
        if (!gated(definition)) return false;
        Cycle cycle = CYCLES.get(player.getUUID());
        if (!valid(player, payload.identityId()) || cycle == null
                || !cycle.identity.equals(payload.identityId()) || cycle.pending != null || cycle.released) {
            ModPayloads.rejectDeferredFireRequest(player, payload);
            return true;
        }
        long now = now();
        if (cycle.clock.ready(now)) {
            cycle.clock.commit();
            cycle.lastUse = now;
            return false;
        }
        if (cycle.clock.committed()) {
            ModPayloads.rejectDeferredFireRequest(player, payload);
        } else {
            cycle.pending = payload;
        }
        return true;
    }

    static void release(ServerPlayer player, String identity) {
        Cycle cycle = CYCLES.get(player.getUUID());
        if (cycle == null || !cycle.identity.equals(identity)) return;
        if (cycle.pending == null) CYCLES.remove(player.getUUID());
        else cycle.released = true; // Complete exactly the already-requested first shot.
    }

    public static void removePlayer(UUID id) { CYCLES.remove(id); }
    public static void clear() { CYCLES.clear(); }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        long now = now();
        var iterator = CYCLES.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Cycle cycle = entry.getValue();
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null || !valid(player, cycle.identity)
                    || now > Math.max(cycle.clock.readyAt(), cycle.lastUse) + 2000) {
                if (player != null && cycle.pending != null)
                    ModPayloads.rejectDeferredFireRequest(player, cycle.pending);
                iterator.remove();
                continue;
            }
            if (cycle.pending != null && cycle.clock.ready(now)) {
                var shot = cycle.pending;
                cycle.pending = null;
                cycle.clock.commit();
                cycle.lastUse = now;
                if (cycle.released) iterator.remove();
                ModPayloads.processAcceptedFireRequest(player, shot);
            }
        }
    }

    private static boolean valid(ServerPlayer player, String identity) {
        return player.isAlive() && !player.isSpectator() && identity != null && !identity.isBlank()
                && identity.equals(GunData.identityId(player.getMainHandItem()));
    }

    private static final class Cycle {
        final String identity;
        final FirePreparationClock clock;
        long lastUse;
        boolean released;
        ModPayloads.FirePayload pending;
        Cycle(String identity, FirePreparationClock clock) {
            this.identity = identity;
            this.clock = clock;
            this.lastUse = now();
        }
    }
}
