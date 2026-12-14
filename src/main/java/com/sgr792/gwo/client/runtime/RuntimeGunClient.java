package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.client.animation.GunAnimationController;
import com.sgr792.gwo.client.animation.GunAnimationHandler;
import com.sgr792.gwo.item.GunData;
import java.util.List;
import net.minecraft.client.Minecraft;

public final class RuntimeGunClient {
    public static final RuntimeGunClient INSTANCE = new RuntimeGunClient();

    private final RuntimeAnimationChannelHandler animations = new RuntimeAnimationChannelHandler();
    private final NativeAnimationClockOwner nativeClocks = new NativeAnimationClockOwner(animations);
    private com.sgr792.gwo.content.GunDefinition playbackDefinition;
    // The immutable map is also the publication token used by definition(id).
    private Object contentDefinitions = com.sgr792.gwo.content.WeaponContentRegistry.weaponDefinitions();
    private final RuntimeAnimationMemory memory = new RuntimeAnimationMemory();
    private final RuntimeGunTaskHandler.LifecycleListener memoryListener = this::updateAnimationMemory;
    public RuntimeAnimationMemory memory() { return memory; }
    private final RuntimeAnimationEventBus events = new RuntimeAnimationEventBus();
    private final RuntimeGunTaskHandler tasks = new RuntimeGunTaskHandler(events, animations);
    private final RuntimeInputBuffer inputs = new RuntimeInputBuffer();
    private final IdleActivePlayback idleActive=new IdleActivePlayback();
    IdleActivePlayback idleActive() {return idleActive;}
    private final RuntimeContinuousActionHandler continuousActions =
            new RuntimeContinuousActionHandler(tasks::updateContinuousAction);
    private final RuntimeGunProperties properties = new RuntimeGunProperties();
    private RuntimeAnimationSnapshot lastPoseSnapshot = RuntimeAnimationSnapshot.empty();
    private List<String> lastModuleDebugLines = List.of("module.graph: none");
    private ResetReason lastResetReason = ResetReason.MANUAL;

    private RuntimeGunClient() {
        registerDefaultListeners();
    }

    public RuntimeAnimationChannelHandler animations() {
        return animations;
    }
    public com.sgr792.gwo.media.RuntimePose nativeClockPose() { return nativeClocks.pose(); }

    public boolean contentDefinitionsChanged() {
        return contentDefinitions != com.sgr792.gwo.content.WeaponContentRegistry.weaponDefinitions();
    }

    /** A server-thread reload can publish between client ticks. Defer, never reset inside a task event. */
    public boolean tryPrepareAnimation(com.sgr792.gwo.content.GunDefinition definition) {
        if (contentDefinitionsChanged()) return false;
        prepareAnimation(definition);
        return true;
    }

    public boolean tryPrepareHandoffAnimation(com.sgr792.gwo.content.GunDefinition definition) {
        if (contentDefinitionsChanged()) return false;
        prepareHandoffAnimation(definition);
        return true;
    }

    /** Transfer ownership before starting the incoming draw task, never inside its event. */
    public void prepareHandoffAnimation(com.sgr792.gwo.content.GunDefinition definition) {
        if (playbackDefinition != null && !sameAnimationBinding(playbackDefinition, definition)) {
            reset(ResetReason.WEAPON_CHANGED);
        }
        prepareAnimation(definition);
    }

    /** Called before an event starts/queues its first channel, including custom Lua states. */
    public void prepareAnimation(com.sgr792.gwo.content.GunDefinition definition) {
        if (definition == null || definition.gltfModel() == null || playbackDefinition == definition) return;
        if (sameAnimationBinding(playbackDefinition, definition)) return;
        var model = com.sgr792.gwo.client.GltfModelCache.getGun(definition.gltfModel());
        if (model.isEmpty()) throw new IllegalStateException("Weapon animation model is unavailable");
        if (model.hasNativePose()) {
            var bank = com.sgr792.gwo.client.animation.GunAnimationSetCache.resolveForPlayback(model, definition);
            nativeClocks.bind(definition, () -> model.openNativePose(bank), state -> {
                var settings = definition.animationController().channel(state);
                String clip = definition.animationClip(settings == null ? state : settings.clip());
                if (bank.exactClip(clip) == null)
                    throw new IllegalStateException("Protected animation clip is unavailable: " + clip);
                return clip;
            });
        } else if (playbackDefinition != null) {
            throw new IllegalStateException("Reset weapon animation before changing its definition");
        }
        playbackDefinition = definition;
        animations.configurePersistentLoops(definition.poseGraph());
    }

    static boolean sameAnimationBinding(com.sgr792.gwo.content.GunDefinition first,
                                        com.sgr792.gwo.content.GunDefinition second) {
        return first != null && second != null
                && first.animationMachine().script() == second.animationMachine().script()
                && java.util.Objects.equals(first.gltfModel(), second.gltfModel())
                && java.util.Objects.equals(first.animationSources(), second.animationSources())
                && java.util.Objects.equals(first.animationClips(), second.animationClips())
                && java.util.Objects.equals(first.animationController(), second.animationController());
    }

    public RuntimeAnimationEventBus events() {
        return events;
    }

    public RuntimeGunTaskHandler tasks() {
        return tasks;
    }

    public RuntimeInputBuffer inputs() {
        return inputs;
    }

    public RuntimeContinuousActionHandler continuousActions() {
        return continuousActions;
    }

    public RuntimeGunProperties properties() {
        return properties;
    }

    public RuntimeAnimationSnapshot lastPoseSnapshot() {
        return lastPoseSnapshot;
    }

    public List<String> lastModuleDebugLines() {
        return lastModuleDebugLines;
    }

    public void setLastPoseSnapshot(RuntimeAnimationSnapshot snapshot) {
        lastPoseSnapshot = snapshot == null ? RuntimeAnimationSnapshot.empty() : snapshot;
    }

    public void setLastModuleDebugLines(List<String> lines) {
        lastModuleDebugLines = lines == null || lines.isEmpty()
                ? List.of("module.graph: none")
                : List.copyOf(lines);
    }

    public void tick() {
        var player = Minecraft.getInstance().player;
        if (player != null && tasks.hasActiveFamily(com.sgr792.gwo.runtime.ActionCatalog.Family.MELEE)
                && inputs.hasPendingMelee(GunData.identityId(player.getMainHandItem()))) {
            animations.retainTransition(GunAnimationHandler.HAND_ACTION, 0.06F);
        }
        animations.tick();
        tasks.tick();
        tasks.enforceAnimationOwnership();
        inputs.tick(player == null ? "" : GunData.identityId(player.getMainHandItem()));
    }

    public void clear() {
        reset(ResetReason.MANUAL);
    }

    public void reset(ResetReason reason) {
        Object definitionsAtStart = com.sgr792.gwo.content.WeaponContentRegistry.weaponDefinitions();
        lastResetReason = reason == null ? ResetReason.MANUAL : reason;
        animations.clearAll();
        idleActive.clear();
        tasks.clear();
        memory.clear();
        animations.unbindNativePose();
        nativeClocks.close();
        playbackDefinition = null;
        inputs.clear();
        continuousActions.clear();
        RuntimeActionSync.INSTANCE.clear();
        events.clear();
        properties.clear();
        lastPoseSnapshot = RuntimeAnimationSnapshot.empty();
        lastModuleDebugLines = List.of("module.graph: none");
        registerDefaultListeners();
        if (lastResetReason == ResetReason.CONTENT_RELOAD || lastResetReason == ResetReason.WORLD_JOIN
                || lastResetReason == ResetReason.WORLD_LEAVE) {
            contentDefinitions = definitionsAtStart;
        }
    }

    private void registerDefaultListeners() {
        GunAnimationController.INSTANCE.register(events);
        RuntimeModuleAnimationEventHandler.INSTANCE.register(events);
        tasks.addLifecycleListener(RuntimeActionSync.INSTANCE);
        tasks.addLifecycleListener(memoryListener);
        com.sgr792.gwo.client.armor.ClientArmorPlateController.installWeaponLifecycleListener(tasks);
    }

    private void updateAnimationMemory(RuntimeGunTaskHandler.LifecycleSnapshot event) {
        memory.accept(playbackDefinition, event);
    }
}
