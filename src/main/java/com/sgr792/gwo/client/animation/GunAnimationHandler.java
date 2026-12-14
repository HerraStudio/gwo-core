package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.animation.FireAnimationStates;
import com.sgr792.gwo.animation.GunSprintStates;
import com.sgr792.gwo.client.runtime.RuntimeAnimationChannelHandler;
import com.sgr792.gwo.client.runtime.RuntimeGunClient;
import com.sgr792.gwo.content.GunDefinition;
import java.util.List;
import net.minecraft.world.item.ItemStack;

public final class GunAnimationHandler {
    public static final String DRAW = "raise";
    public static final String FIRE_PRE = FireAnimationStates.FIRE_PRE;
    public static final String FIRE = FireAnimationStates.FIRE;
    public static final String FIRE_POST = FireAnimationStates.FIRE_POST;
    public static final String FIRE_SETTLE = FireAnimationStates.FIRE_SETTLE;
    public static final String AIM_FIRE = FireAnimationStates.AIM_FIRE;
    public static final String AIM_FIRE_SETTLE = FireAnimationStates.AIM_FIRE_SETTLE;
    public static final String FIRE_LAST = FireAnimationStates.FIRE_LAST;
    public static final String FIRE_LAST_ADS = FireAnimationStates.FIRE_LAST_ADS;
    public static final String FIRE_LAST_SETTLE = FireAnimationStates.FIRE_LAST_SETTLE;
    public static final String AIM_FIRE_LAST_SETTLE = FireAnimationStates.AIM_FIRE_LAST_SETTLE;
    public static final String CHARGE_FIRE = FireAnimationStates.CHARGE_FIRE;
    public static final String CHARGE_FIRE_LAST = FireAnimationStates.CHARGE_FIRE_LAST;
    public static final String DRY_FIRE = "dry_fire";
    public static final String AIM_DRY_FIRE = "aim_dry_fire";
    public static final String RELOAD = "reload";
    public static final String EMPTY_RELOAD = "reload_empty";
    public static final String AIM_RELOAD = "reload_ads";
    public static final String EMPTY_AIM_RELOAD = "reload_empty_ads";
    public static final String ACTION = "action";
    public static final String HAND_ACTION = "hand_action";
    public static final String INSPECT = "inspect";
    public static final String EMPTY_INSPECT = "inspect_empty";
    public static final String RECOIL = "recoil";
    public static final String HOLSTER = "drop";
    public static final String HOLSTER_EMPTY = "drop_empty";
    public static final String SWITCH_FIRE_MODE = "switch_fire_mode";
    public static final String AIM_SWITCH_FIRE_MODE = "aim_switch_fire_mode";
    public static final String SWITCH_TO_SEMI = "selectsemi_on";
    public static final String SWITCH_TO_BURST = "switch_to_burst";
    public static final String SWITCH_TO_AUTO = "selectsemi_off";
    public static final String SWITCH_TO_CHARGE = "switch_to_charge";
    public static final String AIM_SWITCH_TO_SEMI = "selectsemi_on_ads";
    public static final String AIM_SWITCH_TO_BURST = "aim_switch_to_burst";
    public static final String AIM_SWITCH_TO_AUTO = "selectsemi_off_ads";
    public static final String AIM_SWITCH_TO_CHARGE = "aim_switch_to_charge";
    public static final String FIRE_MODE_STATE = "fire_mode_state";
    public static final String FIREMODE_SEMI_STATIC = "firemode_semi_static";
    public static final String FIREMODE_BURST_STATIC = "firemode_burst_static";
    public static final String FIREMODE_AUTO_STATIC = "firemode_auto_static";
    public static final String FIREMODE_CHARGE_STATIC = "firemode_charge_static";
    public static final String SELECT_FIRE_EMPTY = "select_fire_empty";
    public static final String AIM_SELECT_FIRE_EMPTY = "aim_select_fire_empty";
    public static final String AIM_TRANSITION = "aim_transition";
    public static final String AIM_IN = "ads_up";
    public static final String AIM_OUT = "ads_down";
    public static final String AIM_DOWN_SETTLE = "ads_down_settle";
    public static final String EMPTY_STATE = "empty_state";
    public static final String EMPTY_ADDITIVE = "empty_additive";
    public static final String BULLET_ADDITIVE = "bullet_additive";
    public static final String SPRINT = GunSprintStates.SPRINT;
    public static final String SPRINT_IN = GunSprintStates.SPRINT_IN;
    public static final String SPRINT_LOOP = GunSprintStates.SPRINT_LOOP;
    public static final String SPRINT_OUT = GunSprintStates.SPRINT_OUT;
    public static final String SUPER_SPRINT_IN = GunSprintStates.SUPER_SPRINT_IN;
    public static final String SUPER_SPRINT_LOOP = GunSprintStates.SUPER_SPRINT_LOOP;
    public static final String SUPER_SPRINT_OUT = GunSprintStates.SUPER_SPRINT_OUT;
    private static final String[] TRANSIENT_FIRST_PERSON_CHANNELS = {
            RELOAD, HAND_ACTION, ACTION, SWITCH_FIRE_MODE, RECOIL, INSPECT, SPRINT
    };
    public static final String MELEE_MISS_01 = "melee_miss_01";
    public static final String MELEE_MISS_02 = "melee_miss_02";
    public static final String MELEE_MISS_03 = "melee_miss_03";
    public static final String MELEE_HIT_01 = "melee_hit_01";
    public static final String MELEE_HIT_02 = "melee_hit_02";
    public static final String MELEE_HIT_03 = "melee_hit_03";
    public static final String MELEE_FATAL_01 = "melee_fatal_01";
    public static final GunAnimationHandler INSTANCE = new GunAnimationHandler();

    private final RuntimeAnimationChannelHandler channels = RuntimeGunClient.INSTANCE.animations();

    private GunAnimationHandler() {
    }

    public void start(String channel, String clipName, float durationSeconds, boolean loop, boolean keepLastFrame) {
        channels.start(channel, clipName, durationSeconds, loop, keepLastFrame);
    }

    public void start(String channel, String clipName, float durationSeconds,
                      boolean loop, boolean keepLastFrame, float speed) {
        channels.start(channel, clipName, durationSeconds, loop, keepLastFrame, speed);
    }

    public void append(String channel, String clipName, float durationSeconds, boolean loop, boolean keepLastFrame) {
        channels.append(channel, clipName, durationSeconds, loop, keepLastFrame, 1.0F);
    }

    public void append(String channel, String clipName, float durationSeconds,
                       boolean loop, boolean keepLastFrame, float speed) {
        channels.append(channel, clipName, durationSeconds, loop, keepLastFrame, speed);
    }

    public void startState(String stateName, GunDefinition definition) {
        playState(stateName, definition, false, null);
    }

    public void startState(String stateName, GunDefinition definition, ItemStack stack) {
        playState(stateName, definition, false, stack);
    }

    public void startState(String logicalState, String animationState,
                           GunDefinition definition, ItemStack stack) {
        playState(logicalState, animationState, definition, false, stack, 0.0F);
    }

    public void startState(String logicalState, String animationState,
                           GunDefinition definition, ItemStack stack, float transitionSeconds) {
        startState(logicalState, animationState, definition, stack, transitionSeconds, "");
    }

    public void startState(String logicalState, String animationState,
                           GunDefinition definition, ItemStack stack, float transitionSeconds,
                           String ownerId) {
        playState(logicalState, animationState, definition, false, stack, transitionSeconds, ownerId);
    }

    public void appendState(String stateName, GunDefinition definition) {
        playState(stateName, definition, true, null);
    }

    public void appendState(String stateName, GunDefinition definition, ItemStack stack) {
        playState(stateName, definition, true, stack);
    }

    public void appendState(String logicalState, String animationState,
                            GunDefinition definition, ItemStack stack) {
        appendState(logicalState, animationState, definition, stack, "");
    }

    public void appendState(String logicalState, String animationState,
                            GunDefinition definition, ItemStack stack, String ownerId) {
        appendState(logicalState, animationState, definition, stack, 0.0F, ownerId);
    }

    public void appendState(String logicalState, String animationState,
                            GunDefinition definition, ItemStack stack, float transitionSeconds,
                            String ownerId) {
        playState(logicalState, animationState, definition, true, stack, transitionSeconds, ownerId);
    }

    private void playState(String stateName, GunDefinition definition, boolean append, ItemStack stack) {
        playState(stateName, stateName, definition, append, stack, 0.0F, "");
    }

    private void playState(String logicalState, String animationState, GunDefinition definition,
                           boolean append, ItemStack stack, float transitionSeconds) {
        playState(logicalState, animationState, definition, append, stack, transitionSeconds, "");
    }

    private void playState(String logicalState, String animationState, GunDefinition definition,
                           boolean append, ItemStack stack, float transitionSeconds, String ownerId) {
        String stateName = logicalState == null || logicalState.isBlank() ? animationState : logicalState;
        String playbackState = animationState == null || animationState.isBlank() ? stateName : animationState;
        if (!append) {
            RuntimeBoneVisibility.clear();
        }
        GunDefinition.AnimationChannel settings = definition == null
                ? null : definition.animationController().channel(playbackState);
        if (settings == null && definition != null) {
            settings = definition.animationController().channel(stateName);
            playbackState = stateName;
        }
        // Some weapons author a dry-fire sound but no dry-fire pose. Do not invent a
        // protected clip for that optional action; its sound is dispatched separately.
        if (definition != null && definition.gltfModel() != null
                && (DRY_FIRE.equals(playbackState) || AIM_DRY_FIRE.equals(playbackState))) {
            var model = com.sgr792.gwo.client.GltfModelCache.getGun(definition.gltfModel());
            var bank = GunAnimationSetCache.resolveForPlayback(model, definition);
            if (model.hasNativePose()
                    && bank.exactClip(definition.animationClip(settings == null ? playbackState : settings.clip())) == null) return;
        }
        String channel = resolveActionChannel(stateName, settings, definition);
        boolean loop = settings != null && settings.loop();
        // Per-round phases are advanced by a client task on the next 20 Hz tick. Without
        // retaining the authored endpoint, a render frame can observe the clip as finished
        // before the controller starts its successor and briefly fall back to static_idle.
        // The per-round controller explicitly clears the retained channel when the action ends.
        boolean keepLastFrame = shouldKeepLastFrame(stateName, settings, definition);
        float speed = settings == null ? 1.0F : settings.speed();
        float clipStart = settings == null ? 0.0F : Math.max(0.0F, settings.clipStartTime());
        float duration = playbackDuration(playbackState, definition, settings, clipStart);
        List<GunDefinition.AnimationCommand> commands = definition == null
                ? List.of()
                : definition.animationCommands().getOrDefault(playbackState,
                        definition.animationCommands().getOrDefault(stateName, List.of()));
        if (RELOAD.equals(channel)) {
            commands = commands.stream()
                    .filter(command -> !"mask_mag_ammo".equals(command.type()))
                    .toList();
        }
        if (append) {
            channels.append(channel, playbackState, duration, loop, keepLastFrame, speed,
                    clipStart, stack, commands, stateName, ownerId, transitionSeconds);
        } else {
            channels.start(channel, playbackState, duration, loop, keepLastFrame, speed,
                    clipStart, stack, commands, stateName, transitionSeconds, ownerId);
        }
        if (settings != null && settings.nextState() != null && !settings.nextState().isBlank()) {
            appendConfiguredState(channel, settings.nextState(), definition, stack, ownerId);
        }
    }

    public static String resolveActionChannel(String stateName, GunDefinition.AnimationChannel settings,
                                              GunDefinition definition) {
        String channel = switch (stateName) {
            case RELOAD, EMPTY_RELOAD, AIM_RELOAD, EMPTY_AIM_RELOAD -> RELOAD;
            // Machine steps dispatch the selected state directly, including first-draw variants.
            // They must also suppress the procedural equip translation until playback ends.
            case DRAW, "raise_first", HOLSTER, "raise_first_barcomp", "drop_empty" -> HAND_ACTION;
            case INSPECT, EMPTY_INSPECT -> INSPECT;
            case SWITCH_FIRE_MODE, AIM_SWITCH_FIRE_MODE, SWITCH_TO_SEMI, SWITCH_TO_BURST, SWITCH_TO_AUTO,
                    SWITCH_TO_CHARGE, AIM_SWITCH_TO_SEMI, AIM_SWITCH_TO_BURST, AIM_SWITCH_TO_AUTO,
                    AIM_SWITCH_TO_CHARGE, SELECT_FIRE_EMPTY, AIM_SELECT_FIRE_EMPTY -> SWITCH_FIRE_MODE;
            case AIM_IN, AIM_OUT, AIM_DOWN_SETTLE, "down_settle" -> AIM_TRANSITION;
            case EMPTY_ADDITIVE, "idle_empty_additive" -> EMPTY_STATE;
            case FIRE_PRE, FIRE, FIRE_POST, FIRE_SETTLE, AIM_FIRE, AIM_FIRE_SETTLE,
                    FIRE_LAST, FIRE_LAST_ADS, FIRE_LAST_SETTLE, AIM_FIRE_LAST_SETTLE, CHARGE_FIRE,
                    CHARGE_FIRE_LAST, DRY_FIRE, AIM_DRY_FIRE -> RECOIL;
            case SPRINT_IN, SPRINT_LOOP, SPRINT_OUT, SUPER_SPRINT_IN, SUPER_SPRINT_LOOP, "super_sprint_loop_proto",
                    SUPER_SPRINT_OUT -> SPRINT;
            default -> stateName;
        };
        String perRoundChannel = perRoundActionChannel(stateName, definition);
        if (perRoundChannel != null) {
            channel = perRoundChannel;
        } else if (channel.equals(stateName) && settings != null
                && settings.layer() != null && !settings.layer().isBlank()) {
            // Content-defined actions are not required to use one of GWO's legacy fixed names.
            // Route an otherwise unknown state through its authored pose-graph layer instead of
            // creating an orphan channel that no graph layer ever samples.
            channel = settings.layer();
        }
        if (isMeleeState(stateName)) {
            channel = HAND_ACTION;
        }
        if (isShootState(stateName) && settings != null && settings.layer() != null
                && !settings.layer().isBlank()) {
            channel = settings.layer();
        }
        return channel;
    }

    static boolean shouldKeepLastFrame(String stateName, GunDefinition.AnimationChannel settings,
                                       GunDefinition definition) {
        return settings != null && settings.keepLastFrame()
                || holdsFireEndpointForCycle(stateName, definition)
                || perRoundActionChannel(stateName, definition) != null;
    }

    static boolean holdsFireEndpointForCycle(String stateName, GunDefinition definition) {
        if (definition == null || definition.cycleAction() == null
                || !definition.cycleAction().enabled()) return false;
        return FIRE.equals(stateName) || AIM_FIRE.equals(stateName)
                || FIRE_LAST.equals(stateName) || FIRE_LAST_ADS.equals(stateName);
    }

    private void appendConfiguredState(String channel, String stateName,
                                       GunDefinition definition, ItemStack stack, String ownerId) {
        GunDefinition.AnimationChannel settings = definition == null
                ? null
                : definition.animationController().channel(stateName);
        if (settings == null) {
            return;
        }
        float clipStart = Math.max(0.0F, settings.clipStartTime());
        float duration = playbackDuration(stateName, definition, settings, clipStart);
        List<GunDefinition.AnimationCommand> commands = definition.animationCommands()
                .getOrDefault(stateName, List.of());
        channels.append(channel, stateName, duration, settings.loop(), settings.keepLastFrame(),
                settings.speed(), clipStart, stack, commands, stateName, ownerId,
                settings.fadeIn() / Math.max(0.001F, settings.speed()));
    }

    private static float playbackDuration(String stateName, GunDefinition definition,
                                          GunDefinition.AnimationChannel settings, float clipStart) {
        float clipLength = durationFor(stateName, definition);
        float clipEnd = settings != null && settings.clipEndTime() >= 0.0F
                ? Math.min(clipLength, settings.clipEndTime())
                : clipLength;
        return Math.max(0.0F, clipEnd - Math.min(clipStart, clipEnd));
    }

    private static boolean isShootState(String stateName) {
        return FireAnimationStates.isFireAction(stateName);
    }

    private static boolean isMeleeState(String stateName) {
        return com.sgr792.gwo.animation.WeaponAnimationNames.isMelee(stateName);
    }

    public void tick() {
        RuntimeGunClient.INSTANCE.tick();
    }

    /**
     * Preserve authored hip/ADS recovery pairs. Legacy weapons without an aimed recovery
     * still discard the hip-only tail when ADS starts, keeping their original behavior.
     */
    public void cancelHipFireSettleForAim() { cancelHipFireSettleForAim(null); }

    public void cancelHipFireSettleForAim(GunDefinition definition) {
        RuntimeAnimationChannelHandler.Sequence recoil = channels.channel(RECOIL);
        if (recoil == null) return;
        String state = recoil.logicalState();
        if (definition != null) {
            var channel = definition.animationController().channel(state);
            String recovery = channel != null && !channel.nextState().isBlank()
                    ? channel.nextState() : state;
            String paired = definition.pairedAimActions().get(recovery);
            if (paired != null && definition.animationController().channel(paired) != null) return;
        }
        switch (state) {
            case FIRE, FIRE_LAST -> channels.discardQueuedSegments(RECOIL);
            case FIRE_SETTLE, FIRE_LAST_SETTLE -> channels.clear(RECOIL);
            default -> {
            }
        }
    }

    public void clear() {
        RuntimeGunClient.INSTANCE.animations().clearAll();
    }

    public RuntimeAnimationChannelHandler.Sequence activeFirstPersonAction() {
        return channels.firstActive(RELOAD, HAND_ACTION, ACTION, SWITCH_FIRE_MODE, AIM_TRANSITION, RECOIL, INSPECT);
    }

    /** Returns finite motion before the transition channel used to gate ADS sight calibration. */
    public RuntimeAnimationChannelHandler.Sequence activeSightCalibrationAction() {
        RuntimeAnimationChannelHandler.Sequence moving = activeTransientFirstPersonAction();
        if (isStillMoving(moving)) {
            return moving;
        }
        RuntimeAnimationChannelHandler.Sequence transition = channels.channel(AIM_TRANSITION);
        return isStillMoving(transition) ? transition : null;
    }

    private static boolean isStillMoving(RuntimeAnimationChannelHandler.Sequence sequence) {
        // Rendering can observe a finite sequence after its clock has ended but before the next
        // client tick removes it from the channel table. Its pose weight is already zero then,
        // so sight calibration must also treat it as inactive on that same render frame.
        return sequence != null && !sequence.finished();
    }

    /** A finite action that may intentionally move the authored camera/view markers. */
    public RuntimeAnimationChannelHandler.Sequence activeTransientFirstPersonAction() {
        return channels.firstActive(TRANSIENT_FIRST_PERSON_CHANNELS);
    }

    public boolean blocksAiming() {
        return channels.firstActive(HAND_ACTION, INSPECT) != null;
    }

    public boolean blocksCantedAiming() {
        return channels.firstActive(RELOAD, HAND_ACTION, ACTION, SWITCH_FIRE_MODE, INSPECT) != null;
    }

    public static List<String> aimTransitionStates(boolean aiming, GunDefinition definition) {
        if (aiming) {
            return List.of(AIM_IN);
        }
        String settle = definition != null && definition.animationController().channel("down_settle") != null
                ? "down_settle" : AIM_DOWN_SETTLE;
        boolean hasSettle = definition != null
                && definition.animationController() != null
                && definition.animationController().channel(settle) != null;
        return hasSettle ? List.of(AIM_OUT, settle) : List.of(AIM_OUT);
    }

    public RuntimeAnimationChannelHandler.Sequence channel(String channel) {
        return channels.channel(channel);
    }

    private static String perRoundActionChannel(String stateName, GunDefinition definition) {
        if (stateName == null || stateName.isBlank() || definition == null
                || definition.perRoundReload() == null || !definition.perRoundReload().enabled()) {
            return null;
        }
        if (definition.cycleAction() != null && definition.cycleAction().enabled()) {
            String cycleState = definition.cycleAction().clip("rechamber");
            if (stateName.equals(cycleState)
                    || stateName.equals(definition.pairedAimActions().get(cycleState))) return ACTION;
        }
        for (var entry : definition.perRoundReload().clips().entrySet()) {
            if ("rechamber".equals(entry.getKey())) continue;
            String hipState = entry.getValue();
            if (hipState == null || hipState.isBlank()) continue;
            String aimState = definition.pairedAimActions().get(hipState);
            if (!stateName.equals(hipState) && !stateName.equals(aimState)) continue;
            return RELOAD;
        }
        return null;
    }

    private static float durationFor(String stateName, GunDefinition definition) {
        return AnimationDurationResolver.clipDuration(stateName, definition, fallbackDuration(stateName));
    }

    private static float fallbackDuration(String stateName) {
        return switch (stateName) {
            case DRAW -> 0.6F;
            case HOLSTER -> 0.35F;
            case FIRE_PRE -> 0.03F;
            case FIRE -> 0.12F;
            case FIRE_POST -> 0.10F;
            case FIRE_SETTLE, AIM_FIRE_SETTLE, FIRE_LAST_SETTLE, AIM_FIRE_LAST_SETTLE -> 44.0F / 60.0F;
            case AIM_FIRE, FIRE_LAST, FIRE_LAST_ADS, CHARGE_FIRE, CHARGE_FIRE_LAST -> 0.22F;
            case DRY_FIRE, AIM_DRY_FIRE -> 0.16F;
            case SWITCH_FIRE_MODE, AIM_SWITCH_FIRE_MODE, SWITCH_TO_SEMI, SWITCH_TO_BURST, SWITCH_TO_AUTO,
                    SWITCH_TO_CHARGE, AIM_SWITCH_TO_SEMI, AIM_SWITCH_TO_BURST, AIM_SWITCH_TO_AUTO,
                    AIM_SWITCH_TO_CHARGE, SELECT_FIRE_EMPTY, AIM_SELECT_FIRE_EMPTY -> 0.25F;
            case AIM_IN, AIM_OUT -> 0.16F;
            case AIM_DOWN_SETTLE -> 8.0F / 30.0F;
            case EMPTY_ADDITIVE -> 1.0F;
            case SPRINT_IN, SPRINT_OUT, SUPER_SPRINT_IN, SUPER_SPRINT_OUT -> 0.2F;
            case SPRINT_LOOP, SUPER_SPRINT_LOOP -> 0.6F;
            case RELOAD, AIM_RELOAD -> 1.5F;
            case EMPTY_RELOAD, EMPTY_AIM_RELOAD -> 1.7F;
            case INSPECT, EMPTY_INSPECT -> 2.0F;
            case MELEE_MISS_01, MELEE_MISS_02, MELEE_MISS_03, MELEE_HIT_01, MELEE_HIT_02, MELEE_HIT_03,
                    MELEE_FATAL_01 -> 1.3F;
            default -> 0.25F;
        };
    }
}
