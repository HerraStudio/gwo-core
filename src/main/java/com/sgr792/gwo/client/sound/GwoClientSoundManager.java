package com.sgr792.gwo.client.sound;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Client-side voice ownership for first-person weapon audio. */
public final class GwoClientSoundManager {
    private static final Map<String, ArrayDeque<AbstractSoundInstance>> CHANNELS = new HashMap<>();

    private GwoClientSoundManager() {
    }

    public static void play(Player player, SoundEvent sound, float volume, float pitch, String requestedChannel) {
        if (player == null || sound == null || player.isSilent()) return;
        String channel = normalizeChannel(requestedChannel);
        playInstance(channel, new WorldPositionedSoundInstance(sound, volume, pitch, player));
    }

    public static void playRemoteFireTail(int entityId, SoundEvent sound, float volume, float pitch) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || sound == null) return;
        Entity entity = minecraft.level.getEntity(entityId);
        if (entity == null || entity.isSilent()) return;
        String channel = remoteFireTailChannel(entityId);
        playInstance(channel, new EntityTrackingSoundInstance(sound, volume, pitch, entity, 64.0F));
    }

    public static void stopLocalFireTail() {
        stopChannel("fire_tail");
    }

    public static void stopRemoteFireTail(int entityId) {
        stopChannel(remoteFireTailChannel(entityId));
    }

    public static void stopAnimationSounds() {
        stopChannel("animation");
    }

    public static void clear() {
        Minecraft minecraft = Minecraft.getInstance();
        CHANNELS.values().forEach(voices -> voices.forEach(minecraft.getSoundManager()::stop));
        CHANNELS.clear();
    }

    private static void stopChannel(String channel) {
        ArrayDeque<AbstractSoundInstance> voices = CHANNELS.remove(channel);
        if (voices == null) return;
        Minecraft minecraft = Minecraft.getInstance();
        voices.forEach(minecraft.getSoundManager()::stop);
    }

    private static void playInstance(String channel, AbstractSoundInstance instance) {
        Minecraft minecraft = Minecraft.getInstance();
        ArrayDeque<AbstractSoundInstance> voices = CHANNELS.computeIfAbsent(channel,
                ignored -> new ArrayDeque<>());
        removeInactive(minecraft, voices);
        // Do not steal an older weapon voice when a new sound starts. In
        // particular, automatic and burst fire must retain each shot's full
        // authored tail instead of cutting it at the next round.
        voices.addLast(instance);
        minecraft.getSoundManager().play(instance);
    }

    private static void removeInactive(Minecraft minecraft, ArrayDeque<AbstractSoundInstance> voices) {
        Iterator<AbstractSoundInstance> iterator = voices.iterator();
        while (iterator.hasNext()) {
            if (!minecraft.getSoundManager().isActive(iterator.next())) {
                iterator.remove();
            }
        }
    }

    private static String normalizeChannel(String channel) {
        if (channel == null || channel.isBlank()) return "weapon";
        if (channel.startsWith("animation:")) return "animation";
        if (channel.startsWith("fire_tail")) return "fire_tail";
        if (channel.startsWith("fire")) return "fire";
        return channel;
    }

    private static String remoteFireTailChannel(int entityId) {
        return "remote_fire_tail:" + entityId;
    }

    /**
     * Weapon sounds must expose a real world-space origin so environmental
     * audio processors can evaluate the room around the shooter. Keep the
     * origin at the shooter's eye for the whole authored sound instead of
     * binding it to the listener or moving it after playback starts.
     */
    private static final class WorldPositionedSoundInstance extends AbstractSoundInstance {
        private WorldPositionedSoundInstance(SoundEvent event, float volume, float pitch, Player player) {
            super(event, SoundSource.PLAYERS, RandomSource.create());
            this.volume = volume;
            this.pitch = pitch;
            this.relative = false;
            this.attenuation = Attenuation.LINEAR;
            this.x = player.getX();
            this.y = player.getEyeY();
            this.z = player.getZ();
        }
    }

    private static final class EntityTrackingSoundInstance extends AbstractTickableSoundInstance {
        private final WeakReference<Entity> entityRef;
        private final float baseVolume;
        private final float maxDistance;

        private EntityTrackingSoundInstance(SoundEvent event, float volume, float pitch,
                                            Entity entity, float maxDistance) {
            super(event, SoundSource.PLAYERS, RandomSource.create());
            this.entityRef = new WeakReference<>(entity);
            this.baseVolume = volume;
            this.maxDistance = maxDistance;
            this.pitch = pitch;
            this.relative = false;
            this.attenuation = Attenuation.NONE;
            update(entity);
        }

        @Override
        public void tick() {
            Entity entity = entityRef.get();
            if (entity == null || entity.isRemoved()
                    || entity instanceof LivingEntity living && living.isDeadOrDying()) {
                stop();
                return;
            }
            update(entity);
        }

        private void update(Entity entity) {
            this.x = entity.getX();
            this.y = entity.getEyeY();
            this.z = entity.getZ();
            Player listener = Minecraft.getInstance().player;
            if (listener == null) {
                this.volume = 0.0F;
                return;
            }
            float distance = (float) Math.sqrt(listener.distanceToSqr(x, y, z));
            float normalized = 1.0F - Math.min(1.0F, distance / maxDistance);
            this.volume = baseVolume * normalized * normalized;
        }
    }
}
