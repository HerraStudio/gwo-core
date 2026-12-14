package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.client.animation.AnimationMachinePlanner;
import com.sgr792.gwo.client.animation.AnimationStateSelector;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.runtime.ActionCatalog;
import java.util.List;
import java.util.function.ToLongFunction;
import net.minecraft.world.item.ItemStack;

/**
 * Single compiler from an {@code animation_machine} action declaration to an owned runtime task.
 *
 * <p>Optional actions are disabled when they are not authored. Required actions fail
 * with a precise action id instead of silently falling back to an unrelated clip.</p>
 */
public final class RuntimeAuthoredActionFactory {
    private RuntimeAuthoredActionFactory() {
    }

    public static Result optionalFinite(String actionId, String fallbackState,
                                        GunDefinition definition,
                                        AnimationStateSelector.Context context,
                                        int priority, boolean blockShoot,
                                        boolean blockSprinting, float transitionSeconds,
                                        ItemStack gun, ToLongFunction<String> durationResolver) {
        ActionCatalog catalog = ActionCatalog.require(actionId);
        if (!catalog.finite()) {
            throw new IllegalArgumentException("Action '" + actionId
                    + "' is continuous and cannot be compiled as a finite task");
        }
        if (definition == null) {
            return Result.disabled(actionId, "weapon definition is unavailable");
        }
        GunDefinition.AnimationMachineAction authored = definition.animationMachine().action(actionId);
        if (authored == null) {
            return Result.disabled(actionId, "animation_machine.actions." + actionId + " is not declared");
        }
        if ("continuous".equals(authored.type())) {
            throw new IllegalArgumentException("animation_machine.actions." + actionId
                    + " declares type continuous but the action catalog requires a finite action");
        }

        AnimationStateSelector.Selection selection = AnimationStateSelector.resolve(
                actionId, fallbackState, gun, definition, context);
        String state = selection.state();
        if (authored.visual() && !hasState(definition, state)) {
            return Result.disabled(actionId, "selected missing animation state '" + state + "'");
        }
        ToLongFunction<String> durations = durationResolver == null ? ignored -> 1L : durationResolver;
        AnimationMachinePlanner.Plan plan = AnimationMachinePlanner.plan(
                actionId, state, definition, context, durations);
        if (authored.visual() && plan.steps().stream().anyMatch(step -> !hasState(definition, step.state()))) {
            return Result.disabled(actionId, "sequence contains a missing animation state");
        }
        String identity = gun == null || gun.isEmpty() ? "" : GunData.identityId(gun);
        RuntimeGunTaskHandler.Task task = RuntimeGunTasks.plannedAction(
                actionId, priority, blockShoot, blockSprinting, plan.durationMs(), plan,
                Math.max(transitionSeconds, selection.transitionSeconds()),
                authored.visual() ? gun : null, identity, List.of());
        return Result.ready(actionId, state, task);
    }

    public static RuntimeGunTaskHandler.Task requireFinite(String actionId, String fallbackState,
                                                            GunDefinition definition,
                                                            AnimationStateSelector.Context context,
                                                            int priority, boolean blockShoot,
                                                            boolean blockSprinting,
                                                            float transitionSeconds, ItemStack gun,
                                                            ToLongFunction<String> durationResolver) {
        Result result = optionalFinite(actionId, fallbackState, definition, context, priority,
                blockShoot, blockSprinting, transitionSeconds, gun, durationResolver);
        if (!result.ready()) {
            throw new IllegalArgumentException("Required weapon action '" + actionId
                    + "' is disabled: " + result.reason());
        }
        return result.task();
    }

    private static boolean hasState(GunDefinition definition, String state) {
        return state != null && !state.isBlank()
                && (definition.animationController().channel(state) != null
                || definition.animationClips().containsKey(state));
    }

    public enum Status {
        READY,
        DISABLED
    }

    public record Result(Status status, String actionId, String state,
                         RuntimeGunTaskHandler.Task task, String reason) {
        public Result {
            status = status == null ? Status.DISABLED : status;
            actionId = actionId == null ? "" : actionId;
            state = state == null ? "" : state;
            reason = reason == null ? "" : reason;
        }

        public static Result ready(String actionId, String state, RuntimeGunTaskHandler.Task task) {
            return new Result(Status.READY, actionId, state, task, "");
        }

        public static Result disabled(String actionId, String reason) {
            return new Result(Status.DISABLED, actionId, "", null, reason);
        }

        public boolean ready() {
            return status == Status.READY && task != null;
        }
    }
}
