package com.sgr792.gwo.network;

import com.sgr792.gwo.GwoMod;
import com.sgr792.gwo.content.GunCooldowns;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.FireMode;
import com.sgr792.gwo.item.GunData;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Small bounded queue for fire packets that arrive before the server cadence boundary.
 * It absorbs LAN packet bunching without allowing an unbounded catch-up burst.
 */
@EventBusSubscriber(modid = GwoMod.MOD_ID)
public final class ServerAutomaticFireQueue {
    static final int MAX_PENDING_PER_PLAYER = 4;
    static final long MAX_SEMI_WAIT_MS = 500L;
    static final long SEMI_DISPATCH_GRACE_MS = 150L;
    private static final Map<UUID, ArrayDeque<PendingShot>> PENDING = new HashMap<>();

    private ServerAutomaticFireQueue() {
    }

    public static boolean deferIfRequired(ServerPlayer player, ModPayloads.FirePayload payload,
                                          ItemStack gun, GunDefinition definition) {
        if (player == null || payload == null || gun == null || gun.isEmpty() || definition == null
                || (GunData.mode(gun) != FireMode.AUTO && GunData.mode(gun) != FireMode.SEMI)) {
            return false;
        }
        ArrayDeque<PendingShot> queue = PENDING.get(player.getUUID());
        FireMode mode = GunData.mode(gun);
        long now = System.currentTimeMillis();
        // Network work may run before Post tick. Finish a ready older click before
        // deciding whether the new click fits; never let it overtake the older one.
        if (queue != null) dispatchPending(player, queue, now);
        boolean alreadyQueued = queue != null && queue.stream().anyMatch(p -> p.payload().hand() == payload.hand());
        long remaining = GunCooldowns.remainingMs(player, gun, payload.hand());
        long lifetimeMs = pendingLifetimeMs(definition.shotCooldownMs());
        if (mode == FireMode.SEMI) {
            if (!alreadyQueued && remaining <= 0L) return false;
            lifetimeMs = semiQueueLifetimeMs(remaining, definition.shotCooldownMs(),
                    queue == null ? 0 : (int) queue.stream().filter(p -> p.payload().hand() == payload.hand()).count(),
                    GunCooldowns.isActionLocked(player, gun));
            if (lifetimeMs == 0L) {
                ModPayloads.rejectDeferredFireRequest(player, payload);
                return true;
            }
        } else if (!alreadyQueued && remaining <= 0L) return false;

        if (queue == null) {
            queue = new ArrayDeque<>();
            PENDING.put(player.getUUID(), queue);
        }
        if (queue.size() >= MAX_PENDING_PER_PLAYER) {
            ModPayloads.rejectDeferredFireRequest(player, payload);
            return true;
        }
        queue.addLast(new PendingShot(payload, now + lifetimeMs, mode));
        return true;
    }

    @SubscribeEvent
    public static void serverTick(ServerTickEvent.Post event) {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, ArrayDeque<PendingShot>>> players = PENDING.entrySet().iterator();
        while (players.hasNext()) {
            Map.Entry<UUID, ArrayDeque<PendingShot>> entry = players.next();
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            ArrayDeque<PendingShot> queue = entry.getValue();
            if (player == null) {
                players.remove();
                continue;
            }

            dispatchPending(player, queue, now);
            if (queue.isEmpty()) players.remove();
        }
    }

    private static void dispatchPending(ServerPlayer player, ArrayDeque<PendingShot> queue, long now) {
        if (queue.stream().anyMatch(p -> p.payload().hand() != com.sgr792.gwo.item.WeaponHand.SINGLE)) {
            var fired = java.util.EnumSet.noneOf(com.sgr792.gwo.item.WeaponHand.class);
            var pendingShots = queue.iterator();
            while (pendingShots.hasNext()) {
                PendingShot pending = pendingShots.next();
                ItemStack gun = findMainHandGun(player, pending.payload().identityId());
                if (pending.expiresAtMs() < now || gun.isEmpty() || !player.isAlive() || player.isSpectator()
                        || GunData.mode(gun) != pending.mode() || GunCooldowns.isActionLocked(player, gun)) {
                    pendingShots.remove();
                    ModPayloads.rejectDeferredFireRequest(player, pending.payload());
                } else if (!fired.contains(pending.payload().hand())
                        && GunCooldowns.remainingMs(player, gun, pending.payload().hand()) <= 0L) {
                    pendingShots.remove();
                    fired.add(pending.payload().hand());
                    ModPayloads.processAcceptedFireRequest(player, pending.payload());
                }
            }
            return;
        }
        while (!queue.isEmpty()) {
            PendingShot pending = queue.peekFirst();
            ItemStack gun = findMainHandGun(player, pending.payload().identityId());
            if (pending.expiresAtMs() < now || gun.isEmpty() || !player.isAlive() || player.isSpectator()
                    || GunData.mode(gun) != pending.mode()
                    || GunCooldowns.isActionLocked(player, gun)) {
                ModPayloads.rejectDeferredFireRequest(player, queue.removeFirst().payload());
                continue;
            }
            if (GunCooldowns.remainingMs(player, gun) <= 0L) {
                queue.removeFirst();
                ModPayloads.processAcceptedFireRequest(player, pending.payload());
            }
            // At most one valid shot per dispatch; no burst to catch up after a stall.
            return;
        }
    }

    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        PENDING.clear();
    }

    static long pendingLifetimeMs(long fireIntervalMs) {
        return Math.clamp(Math.max(1L, fireIntervalMs) * 3L + 100L, 150L, 500L);
    }

    private static ItemStack findMainHandGun(ServerPlayer player, String identityId) {
        ItemStack gun = player.getMainHandItem();
        return identityId != null && identityId.equals(GunData.identityId(gun))
                ? gun : ItemStack.EMPTY;
    }

    static long semiQueueLifetimeMs(long remainingMs, long intervalMs, int pendingCount, boolean actionLocked) {
        if (actionLocked || pendingCount < 0 || pendingCount >= MAX_PENDING_PER_PLAYER
                || remainingMs <= 0L && pendingCount == 0) return 0L;
        long wait = Math.max(0L, remainingMs)
                + (long) pendingCount * Math.max(1L, intervalMs);
        // These are clicks already admitted by the client cooldown, not new input
        // buffering. Keep both their backlog and acknowledgement delay bounded.
        return wait <= MAX_SEMI_WAIT_MS ? wait + SEMI_DISPATCH_GRACE_MS : 0L;
    }

    private record PendingShot(ModPayloads.FirePayload payload, long expiresAtMs, FireMode mode) {
    }
}
