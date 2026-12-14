package com.sgr792.gwo.client.thirdperson;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class ThirdPersonGunPoseStates {
    private static final float AIMING_PROGRESS_THRESHOLD = 0.02F;
    private record PlayerPose(String identity, ThirdPersonGunPoseState state) {}

    private static final Map<UUID, PlayerPose> PLAYER_STATES = new HashMap<>();
    private static final Map<String, ThirdPersonGunPoseState> PREVIEWS = new HashMap<>();

    private ThirdPersonGunPoseStates() {
    }

    public static void tickLocal(Player player, ItemStack stack, GunDefinition definition, boolean aiming) {
        if (player == null) return;
        if (!active(definition, stack)) {
            clear(player);
            return;
        }
        GunDefinition.ThirdPersonPoseSettings settings = definition.thirdPersonPose();
        String identity = GunData.identityId(stack);
        ThirdPersonGunPoseState state = update(OwnerQualifiedGunKey.of(player.getUUID(), identity), true);
        state.tick(aiming, false, player.isSprinting(), settings.raiseSpeed(), settings.lowerSpeed(),
                settings.shootHoldTicks(), settings.sprintLowerWeight());
    }

    public static void markShot(ItemStack stack, GunDefinition definition) {
        if (!active(definition, stack)) return;
        markShot(null, GunData.identityId(stack), definition.thirdPersonPose().shootHoldTicks());
    }

    public static void markShot(UUID ownerId, ItemStack stack, GunDefinition definition) {
        if (!active(definition, stack)) return;
        markShot(ownerId, GunData.identityId(stack), definition.thirdPersonPose().shootHoldTicks());
    }

    public static void markRemoteShot(Player player, ItemStack stack, GunDefinition definition, String identityId) {
        if (player == null || !active(definition, stack)) return;
        String stackIdentity = GunData.identityId(stack);
        if (identityId != null && !identityId.isBlank() && !identityId.equals(stackIdentity)) return;
        GunDefinition.ThirdPersonPoseSettings settings = definition.thirdPersonPose();
        markRemoteShot(player.getUUID(), stackIdentity, settings.shootHoldTicks(), settings.raiseSpeed(),
                settings.lowerSpeed(), player.isSprinting(), settings.sprintLowerWeight());
    }

    public static void tickRemote(Player player, ItemStack stack, GunDefinition definition) {
        tickRemote(player, stack, definition, false);
    }

    public static void tickRemote(Player player, ItemStack stack, GunDefinition definition, boolean aiming) {
        if (player == null) return;
        if (!active(definition, stack)) {
            clear(player);
            return;
        }
        GunDefinition.ThirdPersonPoseSettings settings = definition.thirdPersonPose();
        tickRemote(player.getUUID(), GunData.identityId(stack), aiming, player.isSprinting(), settings.raiseSpeed(),
                settings.lowerSpeed(), settings.shootHoldTicks(), settings.sprintLowerWeight());
    }

    static void markShot(UUID playerId, String identityId, int shootHoldTicks) {
        if (identityId == null || identityId.isBlank()) return;
        OwnerQualifiedGunKey key = OwnerQualifiedGunKey.of(playerId, identityId);
        if (!key.valid()) return;
        ThirdPersonGunPoseState state = update(key, true);
        state.markShot(shootHoldTicks);
    }

    static void markRemoteShot(UUID playerId, String identityId, int shootHoldTicks, float raiseSpeed,
                               float lowerSpeed, boolean sprinting, float sprintLowerWeight) {
        if (playerId == null || identityId == null || identityId.isBlank()) return;
        OwnerQualifiedGunKey key = OwnerQualifiedGunKey.of(playerId, identityId);
        ThirdPersonGunPoseState state = update(key, true);
        state.tick(false, true, sprinting, raiseSpeed, lowerSpeed, shootHoldTicks, sprintLowerWeight);
    }

    static void tickRemote(UUID playerId, String identityId, boolean aiming, boolean sprinting, float raiseSpeed,
                           float lowerSpeed, int shootHoldTicks, float sprintLowerWeight) {
        if (playerId == null || identityId == null || identityId.isBlank()) return;
        OwnerQualifiedGunKey key = OwnerQualifiedGunKey.of(playerId, identityId);
        ThirdPersonGunPoseState state = update(key, aiming);
        if (state == null) return;
        state.tick(aiming, false, sprinting, raiseSpeed, lowerSpeed, shootHoldTicks, sprintLowerWeight);
    }

    static void tickOwnerlessPreview(String identityId, boolean aiming, boolean shooting, boolean sprinting,
                                     float raiseSpeed, float lowerSpeed, int shootHoldTicks,
                                     float sprintLowerWeight) {
        OwnerQualifiedGunKey key = OwnerQualifiedGunKey.ownerless(identityId);
        if (!key.valid()) return;
        ThirdPersonGunPoseState state = update(key, true);
        state.tick(aiming, shooting, sprinting, raiseSpeed, lowerSpeed, shootHoldTicks, sprintLowerWeight);
    }

    private static ThirdPersonGunPoseState update(OwnerQualifiedGunKey key, boolean create) {
        if (key.ownerless()) {
            return create ? PREVIEWS.computeIfAbsent(key.gunIdentity(), ignored -> new ThirdPersonGunPoseState())
                    : PREVIEWS.get(key.gunIdentity());
        }
        PlayerPose current = PLAYER_STATES.get(key.ownerId());
        if (current != null && current.identity().equals(key.gunIdentity())) return current.state();
        if (!create) {
            if (current != null) PLAYER_STATES.remove(key.ownerId());
            return null;
        }
        ThirdPersonGunPoseState state = new ThirdPersonGunPoseState();
        PLAYER_STATES.put(key.ownerId(), new PlayerPose(key.gunIdentity(), state));
        return state;
    }

    private static ThirdPersonGunPoseState lookup(OwnerQualifiedGunKey key) {
        if (key.ownerless()) return PREVIEWS.get(key.gunIdentity());
        PlayerPose current = PLAYER_STATES.get(key.ownerId());
        return current != null && current.identity().equals(key.gunIdentity()) ? current.state() : null;
    }

    public static float progress(Player player, float partialTick) {
        if (player == null) return 0.0F;
        ItemStack stack = player.getMainHandItem();
        return progress(player.getUUID(), stack == null || stack.isEmpty() ? "" : GunData.identityId(stack),
                partialTick);
    }

    static float progress(UUID playerId, float partialTick) {
        if (playerId == null) return 0.0F;
        PlayerPose current = PLAYER_STATES.get(playerId);
        return current == null ? 0.0F : current.state().progress(partialTick);
    }

    static float progress(UUID playerId, String identityId, float partialTick) {
        OwnerQualifiedGunKey key = OwnerQualifiedGunKey.of(playerId, identityId);
        ThirdPersonGunPoseState state = key.valid() ? lookup(key) : null;
        return state == null ? 0.0F : state.progress(partialTick);
    }

    public static float progress(ItemStack stack, float partialTick) {
        if (stack == null || stack.isEmpty()) return 0.0F;
        return progress(GunData.identityId(stack), partialTick);
    }

    static float progress(String identityId, float partialTick) {
        if (identityId == null || identityId.isBlank()) return 0.0F;
        ThirdPersonGunPoseState state = lookup(OwnerQualifiedGunKey.ownerless(identityId));
        return state == null ? 0.0F : state.progress(partialTick);
    }

    public static PoseSnapshot snapshot(Player player, ItemStack stack) {
        UUID ownerId = player == null ? null : player.getUUID();
        String identity = stack == null || stack.isEmpty() ? "" : GunData.identityId(stack);
        return snapshot(ownerId, identity);
    }

    public static PoseSnapshot snapshot(UUID ownerId, String identityId) {
        ThirdPersonGunPoseState state = lookup(OwnerQualifiedGunKey.of(ownerId, identityId));
        return state == null ? PoseSnapshot.EMPTY
                : new PoseSnapshot(state.aiming(), state.shooting(), state.sprinting());
    }

    public record PoseSnapshot(boolean aiming, boolean shooting, boolean sprinting) {
        private static final PoseSnapshot EMPTY = new PoseSnapshot(false, false, false);
    }

    public static void clear(Player player) {
        if (player == null) return;
        PLAYER_STATES.remove(player.getUUID());
    }

    public static void clear(UUID playerId, String identityId) {
        if (playerId == null) {
            if (identityId != null) PREVIEWS.remove(identityId.trim());
            return;
        }
        PlayerPose current = PLAYER_STATES.get(playerId);
        if (current != null && (identityId == null || identityId.isBlank()
                || current.identity().equals(identityId.trim()))) PLAYER_STATES.remove(playerId);
    }

    public static void clear() {
        PLAYER_STATES.clear();
        PREVIEWS.clear();
    }

    public static java.util.List<String> debugLines(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return java.util.List.of();
        ThirdPersonGunPoseState state = lookup(
                OwnerQualifiedGunKey.ownerless(GunData.identityId(stack)));
        if (state == null) return java.util.List.of("third_person_pose: inactive");
        return java.util.List.of(String.format(java.util.Locale.ROOT,
                "third_person_pose: %.3f", state.progress(1.0F)));
    }

    public static boolean shouldRaiseForAiming(boolean rawAiming, float aimingProgress) {
        return rawAiming || aimingProgress > AIMING_PROGRESS_THRESHOLD;
    }

    public static float effectiveRenderProgress(float stateProgress, float weaponAimingProgress) {
        return Math.max(Math.clamp(stateProgress, 0.0F, 1.0F),
                Math.clamp(weaponAimingProgress, 0.0F, 1.0F));
    }

    public static float effectiveLocalRenderProgress(float stackProgress, float playerProgress,
                                                     float weaponAimingProgress) {
        return Math.max(Math.clamp(stackProgress, 0.0F, 1.0F),
                effectiveRenderProgress(playerProgress, weaponAimingProgress));
    }

    private static boolean active(GunDefinition definition, ItemStack stack) {
        return definition != null && definition.thirdPersonPose().enabled()
                && stack != null && !stack.isEmpty() && GunData.contentId(stack) != null;
    }
}
