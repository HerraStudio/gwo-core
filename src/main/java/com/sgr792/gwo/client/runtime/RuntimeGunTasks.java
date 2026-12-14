package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.runtime.ActionCatalog;
import com.sgr792.gwo.runtime.RuntimeActionPhase;

import com.sgr792.gwo.client.animation.ReloadPhaseRuleExecutor;
import com.sgr792.gwo.client.animation.AnimationMachinePlanner;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.IAmmoSource;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

public final class RuntimeGunTasks {
    public static final String MASK_MAG_AMMO = "mask_mag_ammo";
    public static final String ACTIVE_MASK_MAG_AMMO = "active_mask_mag_ammo";
    public static final String RELOAD_STATE = "reload_state";
    public static final String RELOAD_AMMO_BEFORE = "reload_ammo_before";
    public static final String RELOAD_CAPACITY = "reload_capacity";
    public static final String RELOAD_EXPECTED_AMMO = "reload_expected_ammo";
    public static final String RELOAD_IDENTITY = "reload_identity";
    public static final String RELOAD_PHASE = "reload_phase";
    public static final String ACTION_ID = "action_id";
    public static final String ACTION_STATE = "action_state";
    public static final String ACTION_PHASE = "action_phase";
    public static final String ACTION_PROGRESS = "action_progress";

    private RuntimeGunTasks() {
    }

    public static RuntimeGunTaskHandler.Task fire(long durationMs) {
        return task("fire", 0, durationMs, false, true);
    }

    public static RuntimeGunTaskHandler.Task fire(long durationMs, String stateName, ItemStack stack) {
        return task("fire", 0, durationMs, false, true, RuntimeAnimationEvents.event(stateName, stack));
    }

    public static RuntimeGunTaskHandler.Task fire(long durationMs, String logicalState, String animationState,
                                                  float transitionSeconds, ItemStack stack) {
        return task("fire", 0, durationMs, false, true,
                RuntimeAnimationEvents.event(logicalState, animationState, stack, transitionSeconds));
    }

    public static RuntimeGunTaskHandler.Task fire(long durationMs,
                                                  List<RuntimeGunTaskHandler.AnimationDispatch> events) {
        return task("fire", 0, durationMs, false, true, events);
    }

    public static RuntimeGunTaskHandler.Task fire(long durationMs,
                                                  List<RuntimeGunTaskHandler.AnimationDispatch> events,
                                                  List<PhasePoint> phases) {
        return fire(durationMs, events, phases, List.of());
    }

    public static RuntimeGunTaskHandler.Task fire(long durationMs,
                                                  List<RuntimeGunTaskHandler.AnimationDispatch> events,
                                                  List<PhasePoint> phases,
                                                  List<RuntimeGunTaskHandler.TimedCallback> callbacks) {
        List<RuntimeGunTaskHandler.AnimationDispatch> safeEvents = events == null ? List.of() : List.copyOf(events);
        String state = safeEvents.isEmpty() ? "fire" : safeEvents.getFirst().stateName();
        RuntimeActionGraph graph = RuntimeActionGraph.of("fire", phases == null ? List.of() : phases.stream()
                .map(phase -> new RuntimeActionGraph.TimedState(
                        phase.name(), phase.phase(), phase.timeMs())).toList());
        return new GunActionTask("fire", state, 0, 0L, Math.max(0L, durationMs),
                false, true, safeEvents, graph, callbacks);
    }

    /**
     * Converts any animation_machine v2 plan into the same owned runtime task used by fire.
     * This is intentionally action-agnostic so reload, rechamber, inspect and future weapon
     * families do not need their own clip scheduler.
     */
    public static RuntimeGunTaskHandler.Task plannedAction(String actionId, int priority,
                                                           boolean blockShoot, boolean blockSprinting,
                                                           long durationMs, AnimationMachinePlanner.Plan plan,
                                                           float initialTransitionSeconds, ItemStack stack,
                                                           String identityId,
                                                           List<RuntimeGunTaskHandler.TimedCallback> callbacks) {
        ActionCatalog.require(actionId);
        AnimationMachinePlanner.Plan safePlan = plan == null
                ? new AnimationMachinePlanner.Plan(Math.max(1L, durationMs), List.of(), List.of())
                : plan;
        List<RuntimeGunTaskHandler.AnimationDispatch> events = new java.util.ArrayList<>();
        List<RuntimeActionGraph.TimedState> states = new java.util.ArrayList<>();
        for (int index = 0; index < safePlan.steps().size(); index++) {
            AnimationMachinePlanner.Step step = safePlan.steps().get(index);
            if (stack != null) {
                events.add(RuntimeAnimationEvents.dispatch(step.state(), stack, index > 0,
                        index == 0 ? initialTransitionSeconds : 0.0F, step.timeMs()));
            }
            states.add(new RuntimeActionGraph.TimedState(step.state(), step.phase(), step.timeMs()));
        }
        String initialState = safePlan.steps().isEmpty() ? actionId : safePlan.steps().getFirst().state();
        RuntimeActionGraph graph = RuntimeActionGraph.of(actionId, states);
        return new GunActionTask(actionId, initialState, priority, 0L,
                Math.max(1L, durationMs), blockShoot, blockSprinting,
                List.copyOf(events), graph, callbacks == null ? List.of() : List.copyOf(callbacks), identityId);
    }

    public static RuntimeGunTaskHandler.Task reload(long durationMs) {
        return task("reload", 2, durationMs, true, true);
    }

    public static RuntimeGunTaskHandler.Task reload(long durationMs, long sendDelayMs, int expectedAmmo,
                                                    Runnable sendPacket) {
        return reload(durationMs, sendDelayMs,
                IAmmoSource.ReloadPlan.allowed("reload", Math.max(0, expectedAmmo), 0, Math.max(0, expectedAmmo)),
                sendPacket);
    }

    public static RuntimeGunTaskHandler.Task reload(long durationMs, long sendDelayMs,
                                                    IAmmoSource.ReloadPlan plan,
                                                    Runnable sendPacket) {
        return reload(durationMs, sendDelayMs, plan, "", sendPacket);
    }

    public static RuntimeGunTaskHandler.Task reload(long durationMs, long sendDelayMs,
                                                    IAmmoSource.ReloadPlan plan, String identityId,
                                                    Runnable sendPacket) {
        return reload(durationMs, sendDelayMs, -1L, plan, identityId, sendPacket);
    }

    public static RuntimeGunTaskHandler.Task reload(long durationMs, long sendDelayMs, long maskDelayMs,
                                                    IAmmoSource.ReloadPlan plan, String identityId,
                                                    Runnable sendPacket) {
        return reload(durationMs, sendDelayMs, maskDelayMs, List.of(), plan, identityId, sendPacket);
    }

    public static RuntimeGunTaskHandler.Task reload(long durationMs, long sendDelayMs, long maskDelayMs,
                                                    List<PhasePoint> phases,
                                                    IAmmoSource.ReloadPlan plan, String identityId,
                                                    Runnable sendPacket) {
        return reload(durationMs, sendDelayMs, maskDelayMs, phases, Map.of(), plan, identityId, sendPacket);
    }

    public static RuntimeGunTaskHandler.Task reload(long durationMs, long sendDelayMs, long maskDelayMs,
                                                    List<PhasePoint> phases,
                                                    Map<String, List<GunDefinition.AnimationCommand>> phaseRules,
                                                    IAmmoSource.ReloadPlan plan, String identityId,
                                                    Runnable sendPacket) {
        return reload(durationMs, sendDelayMs, maskDelayMs, phases, phaseRules, null, plan, identityId,
                sendPacket);
    }

    public static RuntimeGunTaskHandler.Task reload(long durationMs, long sendDelayMs, long maskDelayMs,
                                                    List<PhasePoint> phases,
                                                    Map<String, List<GunDefinition.AnimationCommand>> phaseRules,
                                                    GunDefinition.ReloadBones reloadBones,
                                                    IAmmoSource.ReloadPlan plan, String identityId,
                                                    Runnable sendPacket) {
        return reload(durationMs, sendDelayMs, maskDelayMs, phases, phaseRules, reloadBones, plan, identityId,
                sendPacket, ItemStack.EMPTY);
    }

    public static RuntimeGunTaskHandler.Task reload(long durationMs, long sendDelayMs, long maskDelayMs,
                                                    List<PhasePoint> phases,
                                                    Map<String, List<GunDefinition.AnimationCommand>> phaseRules,
                                                    GunDefinition.ReloadBones reloadBones,
                                                    IAmmoSource.ReloadPlan plan, String identityId,
                                                    Runnable sendPacket, ItemStack stack) {
        return reload(durationMs, sendDelayMs, maskDelayMs, phases, phaseRules, reloadBones, plan,
                identityId, sendPacket, stack, null, 0.0F);
    }

    public static RuntimeGunTaskHandler.Task reload(long durationMs, long sendDelayMs, long maskDelayMs,
                                                    List<PhasePoint> phases,
                                                    Map<String, List<GunDefinition.AnimationCommand>> phaseRules,
                                                    GunDefinition.ReloadBones reloadBones,
                                                    IAmmoSource.ReloadPlan plan, String identityId,
                                                    Runnable sendPacket, ItemStack stack,
                                                    AnimationMachinePlanner.Plan machinePlan,
                                                    float transitionSeconds) {
        return new ReloadTask(0L, Math.max(1L, durationMs), Math.max(0L, sendDelayMs),
                maskDelayMs, phases == null ? List.of() : List.copyOf(phases),
                phaseRules == null ? Map.of() : Map.copyOf(phaseRules), reloadBones, plan, identityId,
                sendPacket, stack, machinePlan, transitionSeconds);
    }

    public static RuntimeGunTaskHandler.Task inspect(long durationMs) {
        return task("inspect", 0, durationMs, false, true);
    }

    public static RuntimeGunTaskHandler.Task inspect(long durationMs, String stateName, ItemStack stack) {
        return task("inspect", 0, durationMs, false, true, RuntimeAnimationEvents.event(stateName, stack));
    }

    public static RuntimeGunTaskHandler.Task inspect(long durationMs, String logicalState, String animationState,
                                                     float transitionSeconds, ItemStack stack) {
        return task("inspect", 0, durationMs, false, true,
                RuntimeAnimationEvents.event(logicalState, animationState, stack, transitionSeconds));
    }

    public static RuntimeGunTaskHandler.Task transformWeapon(long durationMs, String state, ItemStack stack) {
        return task("switch_fire_mode", 4, durationMs, true, true,
                RuntimeAnimationEvents.event(state, stack));
    }

    public static RuntimeGunTaskHandler.Task switchFireMode(long durationMs) {
        return task("switch_fire_mode", 0, durationMs, false, false);
    }

    public static RuntimeGunTaskHandler.Task switchFireMode(long durationMs, String stateName, ItemStack stack) {
        return task("switch_fire_mode", 0, durationMs, false, false, RuntimeAnimationEvents.event(stateName, stack));
    }

    public static RuntimeGunTaskHandler.Task switchFireMode(long durationMs, String logicalState,
                                                            String animationState, float transitionSeconds,
                                                            ItemStack stack) {
        return task("switch_fire_mode", 0, durationMs, false, false,
                RuntimeAnimationEvents.event(logicalState, animationState, stack, transitionSeconds));
    }

    public static RuntimeGunTaskHandler.Task handAction(String id, long durationMs) {
        return task(id, 3, durationMs, true, true);
    }

    public static RuntimeGunTaskHandler.Task handAction(String id, long durationMs, ItemStack stack) {
        return task(id, 3, durationMs, true, true, RuntimeAnimationEvents.event(id, stack));
    }

    public static RuntimeGunTaskHandler.Task handAction(String id, long durationMs,
                                                        String stateName, ItemStack stack) {
        return task(id, 3, durationMs, true, true, RuntimeAnimationEvents.event(id, stateName, stack));
    }

    public static RuntimeGunTaskHandler.Task handAction(String id, long durationMs,
                                                        String stateName, float transitionSeconds,
                                                        ItemStack stack) {
        return task(id, 3, durationMs, true, true,
                RuntimeAnimationEvents.event(id, stateName, stack, transitionSeconds));
    }

    public static RuntimeGunTaskHandler.Task melee(long durationMs, String stateName,
                                                   String identityId, ItemStack stack) {
        return new MeleeTask(0L, Math.max(1L, durationMs), stateName, identityId, stack);
    }

    public static RuntimeGunTaskHandler.Task perRoundReloadPhase(long durationMs, String stateName,
                                                                 String identityId, ItemStack stack) {
        return new BoundActionTask("reload", 2, 0L, Math.max(1L, durationMs), stateName,
                identityId, true, true, stack);
    }

    public static RuntimeGunTaskHandler.Task rechamber(long durationMs, String stateName,
                                                       String identityId, ItemStack stack) {
        return new BoundActionTask("rechamber", 2, 0L, Math.max(1L, durationMs), stateName,
                identityId, true, true, stack);
    }

    private static RuntimeGunTaskHandler.Task task(String id, int priority, long durationMs,
                                                   boolean blockShoot, boolean blockSprinting) {
        return task(id, priority, durationMs, blockShoot, blockSprinting, List.of());
    }

    private static RuntimeGunTaskHandler.Task task(String id, int priority, long durationMs,
                                                   boolean blockShoot, boolean blockSprinting,
                                                   List<RuntimeGunTaskHandler.AnimationDispatch> events) {
        List<RuntimeGunTaskHandler.AnimationDispatch> startEvents = events == null ? List.of() : List.copyOf(events);
        String stateName = startEvents.isEmpty() ? id : startEvents.getFirst().stateName();
        return new GunActionTask(id, stateName, priority, 0L, Math.max(0L, durationMs),
                blockShoot, blockSprinting, startEvents, RuntimeActionGraph.single(id, stateName), List.of());
    }

    public record GunActionTask(String id, String stateName, int priority, long startedMs, long durationMs,
                                boolean blockShoot, boolean blockSprinting,
                                List<RuntimeGunTaskHandler.AnimationDispatch> startEvents,
                                RuntimeActionGraph actionGraph,
                                List<RuntimeGunTaskHandler.TimedCallback> timedCallbacks,
                                String boundIdentityId)
            implements RuntimeGunTaskHandler.AnimationDispatchTask, BoundGunTask {
        public GunActionTask(String id, String stateName, int priority, long startedMs, long durationMs,
                             boolean blockShoot, boolean blockSprinting,
                             List<RuntimeGunTaskHandler.AnimationDispatch> startEvents,
                             RuntimeActionGraph actionGraph,
                             List<RuntimeGunTaskHandler.TimedCallback> timedCallbacks) {
            this(id, stateName, priority, startedMs, durationMs, blockShoot, blockSprinting,
                    startEvents, actionGraph, timedCallbacks, "");
        }

        public GunActionTask {
            stateName = stateName == null || stateName.isBlank() ? id : stateName;
            startEvents = startEvents == null ? List.of() : List.copyOf(startEvents);
            actionGraph = actionGraph == null ? RuntimeActionGraph.single(id, stateName) : actionGraph;
            timedCallbacks = timedCallbacks == null ? List.of() : List.copyOf(timedCallbacks);
            boundIdentityId = boundIdentityId == null ? "" : boundIdentityId;
        }

        @Override public String actionStateName() { return stateName; }

        @Override
        public RuntimeGunTaskHandler.Task started() {
            return new GunActionTask(id, stateName, priority, System.currentTimeMillis(), durationMs, blockShoot,
                    blockSprinting, startEvents, actionGraph, timedCallbacks, boundIdentityId);
        }

        @Override
        public RuntimeGunTaskHandler.Task shiftedBy(long pausedMs) {
            return new GunActionTask(id, stateName, priority, startedMs + Math.max(0L, pausedMs), durationMs,
                    blockShoot, blockSprinting, startEvents, actionGraph, timedCallbacks, boundIdentityId);
        }

        @Override
        public void onStart(RuntimeTaskVariables variables) {
            variables.setString(ACTION_ID, id);
            variables.setString(ACTION_STATE, stateName);
            variables.setString(ACTION_PHASE, actionGraph.node(0).phase().id());
            variables.setInt(ACTION_PROGRESS, 0);
        }

        @Override
        public void onTick(long nowMs, RuntimeTaskVariables variables) {
            variables.setInt(ACTION_PROGRESS, Math.round(progress(nowMs) * 1000.0F));
        }

        @Override
        public void onCancel(RuntimeTaskVariables variables) {
            clearActionVariables(variables);
        }

        @Override
        public void onComplete(RuntimeTaskVariables variables) {
            clearActionVariables(variables);
        }

        public float progress(long nowMs) {
            if (durationMs <= 0L) return 1.0F;
            return Math.clamp((nowMs - startedMs) / (float) durationMs, 0.0F, 1.0F);
        }
    }

    public record MeleeTask(long startedMs, long durationMs, String stateName,
                            String boundIdentityId, ItemStack stack)
            implements BoundGunTask, RuntimeGunTaskHandler.AnimationDispatchTask {
        public MeleeTask {
            stateName = stateName == null || stateName.isBlank() ? "melee_miss_01" : stateName;
            boundIdentityId = boundIdentityId == null ? "" : boundIdentityId;
            stack = stack == null ? ItemStack.EMPTY : stack.copy();
        }

        @Override public String id() { return "melee"; }
        @Override public int priority() { return 3; }
        @Override public boolean blockShoot() { return true; }
        @Override public boolean blockSprinting() { return true; }
        @Override public String actionStateName() { return stateName; }

        @Override
        public RuntimeGunTaskHandler.Task started() {
            return new MeleeTask(System.currentTimeMillis(), durationMs, stateName, boundIdentityId, stack);
        }

        @Override
        public RuntimeGunTaskHandler.Task shiftedBy(long pausedMs) {
            return new MeleeTask(startedMs + Math.max(0L, pausedMs), durationMs,
                    stateName, boundIdentityId, stack);
        }

        @Override
        public List<RuntimeGunTaskHandler.AnimationDispatch> startEvents() {
            return RuntimeAnimationEvents.event(stateName, stack);
        }

        @Override
        public void onStart(RuntimeTaskVariables variables) {
            variables.setString(ACTION_ID, id());
            variables.setString(ACTION_STATE, stateName);
            variables.setString(ACTION_PHASE, RuntimeActionPhase.ACTION.id());
            variables.setInt(ACTION_PROGRESS, 0);
        }

        @Override
        public void onTick(long nowMs, RuntimeTaskVariables variables) {
            float progress = durationMs <= 0L ? 1.0F
                    : Math.clamp((nowMs - startedMs) / (float) durationMs, 0.0F, 1.0F);
            variables.setInt(ACTION_PROGRESS, Math.round(progress * 1000.0F));
        }

        @Override public void onCancel(RuntimeTaskVariables variables) { clearActionVariables(variables); }
        @Override public void onComplete(RuntimeTaskVariables variables) { clearActionVariables(variables); }
    }

    public record BoundActionTask(String id, int priority, long startedMs, long durationMs,
                                  String stateName, String boundIdentityId,
                                  boolean blockShoot, boolean blockSprinting, ItemStack stack)
            implements BoundGunTask, RuntimeGunTaskHandler.AnimationDispatchTask {
        public BoundActionTask {
            id = id == null || id.isBlank() ? "action" : id;
            stateName = stateName == null || stateName.isBlank() ? id : stateName;
            boundIdentityId = boundIdentityId == null ? "" : boundIdentityId;
            stack = stack == null ? ItemStack.EMPTY : stack.copy();
        }

        @Override public String actionStateName() { return stateName; }

        @Override
        public RuntimeGunTaskHandler.Task started() {
            return new BoundActionTask(id, priority, System.currentTimeMillis(), durationMs, stateName,
                    boundIdentityId, blockShoot, blockSprinting, stack);
        }

        @Override
        public RuntimeGunTaskHandler.Task shiftedBy(long pausedMs) {
            return new BoundActionTask(id, priority, startedMs + Math.max(0L, pausedMs), durationMs, stateName,
                    boundIdentityId, blockShoot, blockSprinting, stack);
        }

        @Override
        public List<RuntimeGunTaskHandler.AnimationDispatch> startEvents() {
            return RuntimeAnimationEvents.event(stateName, stack);
        }

        @Override
        public void onStart(RuntimeTaskVariables variables) {
            variables.setString(ACTION_ID, id);
            variables.setString(ACTION_STATE, stateName);
            variables.setString(ACTION_PHASE, RuntimeActionPhase.ACTION.id());
            variables.setInt(ACTION_PROGRESS, 0);
        }

        @Override
        public void onTick(long nowMs, RuntimeTaskVariables variables) {
            float progress = durationMs <= 0L ? 1.0F
                    : Math.clamp((nowMs - startedMs) / (float) durationMs, 0.0F, 1.0F);
            variables.setInt(ACTION_PROGRESS, Math.round(progress * 1000.0F));
        }

        @Override public void onCancel(RuntimeTaskVariables variables) { clearActionVariables(variables); }
        @Override public void onComplete(RuntimeTaskVariables variables) { clearActionVariables(variables); }
    }

    private static final class ReloadTask implements BoundGunTask, RuntimeGunTaskHandler.AnimationDispatchTask {
        private final long startedMs;
        private final long durationMs;
        private final long sendDelayMs;
        private final long maskDelayMs;
        private final List<PhasePoint> phases;
        private final RuntimeActionGraph actionGraph;
        private final Map<String, List<GunDefinition.AnimationCommand>> phaseRules;
        private final GunDefinition.ReloadBones reloadBones;
        private final IAmmoSource.ReloadPlan plan;
        private final String identityId;
        private final Runnable sendPacket;
        private final ItemStack stack;
        private final AnimationMachinePlanner.Plan machinePlan;
        private final float transitionSeconds;
        private boolean sent;
        private boolean masked;
        private int phaseIndex = -1;

        private ReloadTask(long startedMs, long durationMs, long sendDelayMs,
                           long maskDelayMs, List<PhasePoint> phases,
                           Map<String, List<GunDefinition.AnimationCommand>> phaseRules,
                           GunDefinition.ReloadBones reloadBones,
                           IAmmoSource.ReloadPlan plan,
                           String identityId, Runnable sendPacket, ItemStack stack,
                           AnimationMachinePlanner.Plan machinePlan, float transitionSeconds) {
            this.startedMs = startedMs;
            this.durationMs = durationMs;
            this.sendDelayMs = sendDelayMs;
            this.maskDelayMs = maskDelayMs;
            this.phases = phases == null ? List.of() : List.copyOf(phases);
            RuntimeActionGraph legacyGraph = RuntimeActionGraph.of("reload", this.phases.stream()
                    .map(phase -> new RuntimeActionGraph.TimedState(phase.name(), phase.phase(), phase.timeMs()))
                    .toList());
            this.actionGraph = machinePlan == null || machinePlan.steps().size() <= 1
                    ? legacyGraph
                    : RuntimeActionGraph.of("reload", machinePlan.steps().stream()
                    .map(step -> new RuntimeActionGraph.TimedState(step.state(), step.phase(), step.timeMs()))
                    .toList());
            this.phaseRules = phaseRules == null ? Map.of() : Map.copyOf(phaseRules);
            this.reloadBones = reloadBones;
            this.plan = plan == null
                    ? IAmmoSource.ReloadPlan.full(0, 0)
                    : plan;
            this.identityId = identityId == null ? "" : identityId;
            this.sendPacket = sendPacket;
            this.stack = stack == null ? ItemStack.EMPTY : stack.copy();
            this.machinePlan = machinePlan;
            this.transitionSeconds = Math.max(0.0F, transitionSeconds);
        }

        @Override
        public String id() {
            return "reload";
        }

        @Override
        public int priority() {
            return 2;
        }

        @Override
        public long startedMs() {
            return startedMs;
        }

        @Override
        public long durationMs() {
            return durationMs;
        }

        @Override
        public RuntimeActionGraph actionGraph() {
            return actionGraph;
        }

        @Override public boolean gameplayCommitted() { return sent; }

        @Override
        public boolean blockShoot() {
            return true;
        }

        @Override
        public boolean blockSprinting() {
            return true;
        }

        @Override
        public String boundIdentityId() {
            return identityId;
        }

        @Override
        public RuntimeGunTaskHandler.Task started() {
            return new ReloadTask(System.currentTimeMillis(), durationMs, sendDelayMs, maskDelayMs, phases,
                    phaseRules, reloadBones, plan, identityId, sendPacket, stack,
                    machinePlan, transitionSeconds);
        }

        @Override
        public RuntimeGunTaskHandler.Task shiftedBy(long pausedMs) {
            ReloadTask shifted = new ReloadTask(startedMs + Math.max(0L, pausedMs), durationMs,
                    sendDelayMs, maskDelayMs, phases, phaseRules, reloadBones, plan, identityId,
                    sendPacket, stack, machinePlan, transitionSeconds);
            shifted.sent = sent;
            shifted.masked = masked;
            shifted.phaseIndex = phaseIndex;
            return shifted;
        }

        @Override
        public List<RuntimeGunTaskHandler.AnimationDispatch> startEvents() {
            if (machinePlan == null || machinePlan.steps().isEmpty()) {
                return RuntimeAnimationEvents.event(plan.stateName(), plan.stateName(), stack, transitionSeconds);
            }
            List<RuntimeGunTaskHandler.AnimationDispatch> events = new java.util.ArrayList<>();
            for (int index = 0; index < machinePlan.steps().size(); index++) {
                AnimationMachinePlanner.Step step = machinePlan.steps().get(index);
                events.add(RuntimeAnimationEvents.dispatch(step.state(), stack, index > 0,
                        index == 0 ? transitionSeconds : 0.0F, step.timeMs()));
            }
            return List.copyOf(events);
        }

        @Override
        public void onStart(RuntimeTaskVariables variables) {
            variables.setString(ACTION_ID, id());
            variables.setString(ACTION_STATE, plan.stateName());
            variables.setString(ACTION_PHASE, RuntimeActionPhase.ENTER.id());
            variables.setInt(ACTION_PROGRESS, 0);
            variables.setString(RELOAD_IDENTITY, identityId);
            variables.setString(RELOAD_STATE, plan.stateName());
            variables.setInt(RELOAD_AMMO_BEFORE, plan.ammoLeft());
            variables.setInt(RELOAD_CAPACITY, plan.capacity());
            variables.setInt(RELOAD_EXPECTED_AMMO, plan.expectedAmmo());
            ReloadMagazineVisual.clear(variables);
            variables.setInt(MASK_MAG_AMMO, plan.expectedAmmo());
            String phase = phases.isEmpty() ? "start" : actionGraph.node(0).state();
            variables.setString(RELOAD_PHASE, phase);
            variables.setString(ACTION_PHASE, actionGraph.node(0).phase().id());
            ReloadPhaseRuleExecutor.execute(phaseRules.getOrDefault(phase, List.of()), reloadBones);
            variables.remove(ACTIVE_MASK_MAG_AMMO);
        }

        @Override
        public void onTick(long nowMs, RuntimeTaskVariables variables) {
            variables.setInt(ACTION_PROGRESS, Math.round(progress(nowMs) * 1000.0F));
            updatePhase(nowMs, variables);
            maskIfDue(nowMs, variables);
            sendIfDue(nowMs);
        }

        @Override
        public void onComplete(RuntimeTaskVariables variables) {
            variables.setInt(ACTION_PROGRESS, 1000);
            updatePhase(Long.MAX_VALUE, variables);
            maskIfDue(Long.MAX_VALUE, variables);
            sendIfDue(Long.MAX_VALUE);
            clearReloadVariables(variables);
            clearActionVariables(variables);
        }

        @Override
        public void onCancel(RuntimeTaskVariables variables) {
            clearReloadVariables(variables);
            clearActionVariables(variables);
        }

        private float progress(long nowMs) {
            if (durationMs <= 0L) return 1.0F;
            return Math.clamp((nowMs - startedMs) / (float) durationMs, 0.0F, 1.0F);
        }

        private void sendIfDue(long nowMs) {
            if (sent || sendPacket == null) return;
            if (nowMs - startedMs < sendDelayMs) return;
            sent = true;
            sendPacket.run();
        }

        private void maskIfDue(long nowMs, RuntimeTaskVariables variables) {
            if (masked || maskDelayMs < 0L) return;
            if (nowMs - startedMs < maskDelayMs) return;
            masked = true;
            variables.copyInt(MASK_MAG_AMMO, ACTIVE_MASK_MAG_AMMO);
        }

        private void updatePhase(long nowMs, RuntimeTaskVariables variables) {
            if (phases.isEmpty()) return;
            long elapsed = nowMs == Long.MAX_VALUE ? Long.MAX_VALUE : Math.max(0L, nowMs - startedMs);
            int nextIndex = actionGraph.indexAt(elapsed);
            if (nextIndex != phaseIndex) {
                phaseIndex = nextIndex;
                RuntimeActionGraph.Node node = actionGraph.node(phaseIndex);
                String phase = node.state();
                variables.setString(RELOAD_PHASE, phase);
                variables.setString(ACTION_PHASE, node.phase().id());
                ReloadPhaseRuleExecutor.execute(phaseRules.getOrDefault(phase, List.of()), reloadBones);
            }
        }

        private static void clearReloadVariables(RuntimeTaskVariables variables) {
            variables.remove(MASK_MAG_AMMO);
            variables.remove(ACTIVE_MASK_MAG_AMMO);
            variables.remove(RELOAD_STATE);
            variables.remove(RELOAD_AMMO_BEFORE);
            variables.remove(RELOAD_CAPACITY);
            variables.remove(RELOAD_EXPECTED_AMMO);
            ReloadMagazineVisual.clear(variables);
            variables.remove(RELOAD_IDENTITY);
            variables.remove(RELOAD_PHASE);
        }
    }

    private static void clearActionVariables(RuntimeTaskVariables variables) {
        variables.remove(ACTION_ID);
        variables.remove(ACTION_STATE);
        variables.remove(ACTION_PHASE);
        variables.remove(ACTION_PROGRESS);
    }

    public record PhasePoint(String name, RuntimeActionPhase phase, long timeMs) {
        public PhasePoint(String name, long timeMs) {
            this(name, RuntimeActionPhase.ACTION, timeMs);
        }

        public PhasePoint {
            phase = phase == null ? RuntimeActionPhase.ACTION : phase;
        }
    }

    public interface BoundGunTask extends RuntimeGunTaskHandler.Task {
        String boundIdentityId();
    }
}
