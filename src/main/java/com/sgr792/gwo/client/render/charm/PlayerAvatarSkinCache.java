package com.sgr792.gwo.client.render.charm;

import com.mojang.logging.LogUtils;
import com.sgr792.gwo.content.GunDefinition;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/** Resolves and retains asynchronously loaded player skins used by avatar charms. */
public final class PlayerAvatarSkinCache {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<UUID, Entry> SKINS = new ConcurrentHashMap<>();

    private PlayerAvatarSkinCache() {}

    public static void clear() { SKINS.clear(); }

    public static ResourceLocation texture(GunDefinition.ModuleDefinition module) {
        String rawUuid = module.states().getOrDefault("player_avatar_uuid", "").trim();
        String name = module.states().getOrDefault("player_avatar_name", "Player").trim();
        UUID uuid;
        try {
            uuid = UUID.fromString(rawUuid);
        } catch (IllegalArgumentException ignored) {
            uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        }
        UUID resolvedUuid = uuid;
        String resolvedName = name;
        Entry entry = SKINS.computeIfAbsent(resolvedUuid,
                key -> new Entry(DefaultPlayerSkin.get(key).texture()));
        if (entry.retry.begin(System.nanoTime() / 1_000_000L)) {
            Minecraft minecraft = Minecraft.getInstance();
            java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                        try {
                            com.mojang.authlib.yggdrasil.ProfileResult result =
                                    minecraft.getMinecraftSessionService().fetchProfile(resolvedUuid, true);
                            if (result != null && result.profile() != null) return result.profile();
                        } catch (RuntimeException error) {
                            throw new java.util.concurrent.CompletionException(error);
                        }
                        throw new IllegalStateException("Player profile is temporarily unavailable");
                    }, Util.backgroundExecutor())
                    .thenCompose(minecraft.getSkinManager()::getOrLoad)
                    .thenAccept(skin -> minecraft.execute(() -> {
                        if (SKINS.get(resolvedUuid) != entry) return;
                        entry.texture = skin.texture();
                        entry.retry.succeeded();
                    }))
                    .exceptionally(error -> {
                        entry.retry.failed(System.nanoTime() / 1_000_000L);
                        LOGGER.warn("Unable to load player avatar skin {} ({})",
                                resolvedName, resolvedUuid, error);
                        return null;
                    });
        }
        return entry.texture;
    }

    private static final class Entry {
        private final SkinRetryState retry = new SkinRetryState();
        private volatile ResourceLocation texture;

        private Entry(ResourceLocation texture) {
            this.texture = texture;
        }
    }
}
