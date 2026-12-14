package com.sgr792.gwo.client;

import com.sgr792.gwo.client.animation.AnimationDurationResolver;
import static com.sgr792.gwo.animation.WeaponAnimationNames.*;
import com.sgr792.gwo.client.animation.AnimationStateSelector;
import com.sgr792.gwo.client.runtime.RuntimeAuthoredActionFactory;
import com.sgr792.gwo.client.runtime.RuntimeGunTaskHandler;
import com.sgr792.gwo.client.runtime.RuntimeGunTasks;
import com.sgr792.gwo.content.GunDefinition;
import net.minecraft.world.item.ItemStack;

/** Authored action timing and reload phase resolution, independent of event dispatch. */
public final class ClientActionTiming {
    private ClientActionTiming() {}

    public static long animationMillis(String stateName, GunDefinition definition, float fallback) {
        return Math.max(1L, (long) (AnimationDurationResolver.duration(stateName, definition, fallback) * 1000.0F));
    }

    public static RuntimeGunTaskHandler.Task plannedTask(
            String actionId, String selectedState, GunDefinition definition,
            AnimationStateSelector.Context context, int priority,
            boolean blockShoot, boolean blockSprinting, float transitionSeconds,
            ItemStack gun, float fallbackSeconds) {
        return RuntimeAuthoredActionFactory.optionalFinite(
                actionId, selectedState, definition, context, priority,
                blockShoot, blockSprinting, transitionSeconds, gun,
                state -> animationMillis(state, definition, fallbackSeconds)).task();
    }

    public static long reloadCommitDelayMs(String stateName, String fallbackState,
                                            GunDefinition definition, long durationMs) {
        if (definition == null || definition.mechanics() == null) {
            throw new IllegalArgumentException("Reload action '" + stateName
                    + "' requires mechanics.action_commit_ms");
        }
        var commits = definition.mechanics().actionCommitMs();
        String key = commits.containsKey(stateName) ? stateName : fallbackState;
        if (!commits.containsKey(stateName) && stateName != null
                && isAds(stateName) && commits.containsKey(hip(stateName))) {
            key = hip(stateName);
        } else if ((key == null || !commits.containsKey(key)) && fallbackState != null
                && isAds(fallbackState)) {
            key = hip(fallbackState);
        }
        if (key == null || key.isBlank() || !commits.containsKey(key)) {
            throw new IllegalArgumentException("Reload action '" + stateName
                    + "' requires mechanics.action_commit_ms." + stateName
                    + " (or logical fallback '" + fallbackState + "')");
        }
        long delayMs = definition.mechanics().commitDelayMs(key, 0);
        if (delayMs > durationMs) {
            throw new IllegalArgumentException("mechanics.action_commit_ms." + key + "="
                    + delayMs + " exceeds visual action duration " + durationMs + " ms");
        }
        return delayMs;
    }

    public static String reloadVisualState(String state, GunDefinition definition) {
        return hasReloadState(state, definition) ? state : null;
    }

    public static String reloadVisualState(String state, String requestedState, GunDefinition definition) {
        // A broad empty-magazine variant must not turn an ADS request into a hip reload.
        if (requestedState != null && isAds(requestedState)
                && (state == null || !isAds(state))) return null;
        return reloadVisualState(state, definition);
    }

    private static boolean hasReloadState(String state, GunDefinition definition) {
        return definition != null && state != null && !state.isBlank()
                && (definition.animationClips().containsKey(state)
                || definition.animationController().channel(state) != null);
    }

    public static boolean reloadSupportsAiming(String state, GunDefinition definition) {
        if (!hasReloadState(state, definition)) return false;
        if (isAds(state)) return true;
        String paired = definition.pairedAimActions().get(state);
        if (paired != null && !paired.isBlank()) return hasReloadState(paired, definition);
        return hasReloadState(state + "_ads", definition) || hasReloadState("ads_" + state, definition);
    }

    public static long reloadMaskDelayMs(String stateName, String fallbackState,
                                          GunDefinition definition) {
        if (definition == null) return -1L;
        java.util.List<GunDefinition.AnimationCommand> commands = definition.animationCommands().get(stateName);
        if (commands == null) {
            commands = definition.animationCommands().getOrDefault(fallbackState, java.util.List.of());
        }
        for (GunDefinition.AnimationCommand command : commands) {
            if ("mask_mag_ammo".equals(command.type())) {
                return Math.max(0L, (long) (command.time() * 1000.0F));
            }
        }
        return -1L;
    }

    public static java.util.List<RuntimeGunTasks.PhasePoint> reloadPhases(
            String stateName, String fallbackState, GunDefinition definition) {
        if (definition == null) return java.util.List.of();
        java.util.List<GunDefinition.ReloadPhase> phases = definition.reloadPhases().get(stateName);
        if (phases == null) {
            phases = definition.reloadPhases().getOrDefault(fallbackState, java.util.List.of());
        }
        return phases.stream()
                .map(phase -> new RuntimeGunTasks.PhasePoint(
                        phase.name(), explicitPhase(definition, "reload", phase.name()),
                        Math.max(0L, (long) (phase.time() * 1000.0F))))
                .toList();
    }

    public static com.sgr792.gwo.runtime.RuntimeActionPhase explicitPhase(
            GunDefinition definition, String actionId, String state) {
        if (definition == null) return com.sgr792.gwo.runtime.RuntimeActionPhase.ACTION;
        GunDefinition.AnimationMachineAction action = definition.animationMachine().action(actionId);
        String phase = action == null ? null : action.statePhases().get(state);
        if (phase == null || phase.isBlank()) {
            return com.sgr792.gwo.runtime.RuntimeActionPhase.ACTION;
        }
        return com.sgr792.gwo.runtime.RuntimeActionPhase.valueOf(
                phase.toUpperCase(java.util.Locale.ROOT));
    }

    public static java.util.Map<String, java.util.List<GunDefinition.AnimationCommand>> reloadPhaseRules(
            String stateName, String fallbackState, GunDefinition definition) {
        if (definition == null) return java.util.Map.of();
        var rules = definition.reloadPhaseRules().get(stateName);
        return rules == null
                ? definition.reloadPhaseRules().getOrDefault(fallbackState, java.util.Map.of())
                : rules;
    }

}
