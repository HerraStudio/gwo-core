package com.sgr792.gwo.client.render.direct;

import com.sgr792.gwo.client.render.context.ModuleRenderInstance;
import com.sgr792.gwo.client.render.context.ModuleRenderPlan;
import com.sgr792.gwo.client.render.context.ModuleVisualState;
import com.sgr792.gwo.client.render.context.ModuleVisibilityPolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Immutable integer-indexed bridge between a compiled weapon scene and its module graph.
 * Runtime rendering never needs to recover module ownership from node-id strings.
 */
public final class DirectFramePlan {
    public static final DirectFramePlan EMPTY = new DirectFramePlan(
            new ModelPlan[0], new ModuleVisualState.TransparentEntry[0], Set.of(), new ModuleVisibilityPolicy.BoneRule[0][],
            List.of(), List.of(), true);

    public record ModelPlan(int modelIndex,
                            int moduleInstanceIndex,
                            ModuleRenderInstance instance,
                            boolean magazine,
                            boolean playerAvatar) {}

    private final List<ModelPlan> specialModels;
    private final List<ModelPlan> weightedModels;
    private final boolean specialsSupported;
    private final ModelPlan[] models;
    private final ModuleVisualState.TransparentEntry[] transparentEntries;
    private final Set<String> occupiedSlots;
    private final ModuleVisibilityPolicy.BoneRule[][] boneRules;

    private DirectFramePlan(ModelPlan[] models,
                            ModuleVisualState.TransparentEntry[] transparentEntries,
                            Set<String> occupiedSlots, ModuleVisibilityPolicy.BoneRule[][] boneRules,
                            List<ModelPlan> specialModels, List<ModelPlan> weightedModels, boolean specialsSupported) {
        this.specialModels = List.copyOf(specialModels);
        this.weightedModels = List.copyOf(weightedModels);
        this.specialsSupported = specialsSupported;
        this.models = models;
        this.boneRules = boneRules;
        this.transparentEntries = transparentEntries;
        this.occupiedSlots = occupiedSlots == null ? Set.of() : occupiedSlots;
    }

    public static DirectFramePlan compile(CompiledWeaponScene scene,
                                          ModuleRenderPlan modules,
                                          Set<String> occupiedSlots) {
        if (scene == null || scene.empty()) return EMPTY;
        ModelPlan[] models = new ModelPlan[scene.models().length];
        List<ModelPlan> specialModels = new ArrayList<>();
        List<ModelPlan> weightedModels = new ArrayList<>();
        boolean specialsSupported = true;
        ModuleVisibilityPolicy.BoneRule[][] rules = new ModuleVisibilityPolicy.BoneRule[models.length][];
        for (CompiledWeaponScene.ModelDescriptor descriptor : scene.models()) {
            int instanceIndex = descriptor.source() == CompiledWeaponScene.SourceKind.MODULE
                    && modules != null ? modules.instanceIndex(descriptor.nodeId()) : -1;
            ModuleRenderInstance instance = modules == null ? null : modules.instance(instanceIndex);
            boolean magazine = instance != null && (equalsMagazine(instance.module().type())
                    || equalsMagazine(instance.module().slot())
                    || equalsMagazine(instance.unit().slotName()));
            boolean avatar = instance != null && Boolean.parseBoolean(
                    instance.module().states().getOrDefault("player_avatar_enabled", "false"));
            models[descriptor.index()] = new ModelPlan(descriptor.index(), instanceIndex,
                    instance, magazine, avatar);
            boolean weighted = instance != null && !descriptor.model().hasNativePose()
                    && !com.sgr792.gwo.client.DeformableModuleRenderer.meshes(instance.model()).isEmpty();
            if (weighted) weightedModels.add(models[descriptor.index()]);
            if (avatar || weighted) specialModels.add(models[descriptor.index()]);
            if (avatar && !hasAvatar(scene, descriptor.index())) specialsSupported = false;
            if (instance != null && !descriptor.model().hasNativePose()) {
                rules[descriptor.index()] = ModuleVisibilityPolicy.compileRules(instance,
                        descriptor.modularModel().boneIndex().names());
            }
        }

        ModuleVisualState.TransparentEntry[] transparent =
                new ModuleVisualState.TransparentEntry[scene.transparentDraws().length];
        for (CompiledWeaponScene.DrawDescriptor draw : scene.transparentDraws()) {
            if (draw.modelIndex() < 0 || draw.modelIndex() >= models.length) continue;
            ModelPlan model = models[draw.modelIndex()];
            ModuleRenderInstance instance = model == null ? null : model.instance();
            if (instance == null || instance.visualState() == null) continue;
            for (ModuleVisualState.TransparentEntry entry : instance.visualState().transparentEntries()) {
                if (entry.nodeNames().equals(draw.nodeNames())
                        || entry.matchedMeshNames().equals(draw.matchedMeshNames())) {
                    transparent[draw.index()] = entry;
                    break;
                }
            }
        }
        return new DirectFramePlan(models, transparent,
                occupiedSlots == null ? Set.of() : Set.copyOf(occupiedSlots), rules,
                specialModels, weightedModels, specialsSupported);
    }

    private static boolean hasAvatar(CompiledWeaponScene scene, int modelIndex) {
        for (var special : scene.specialDraws()) {
            if (special.modelIndex() == modelIndex && special.kind() == CompiledWeaponScene.SpecialKind.PLAYER_AVATAR)
                return true;
        }
        return false;
    }

    public List<ModelPlan> specialModels() { return specialModels; }
    public List<ModelPlan> weightedModels() { return weightedModels; }
    public boolean specialsSupported() { return specialsSupported; }

    public ModuleVisibilityPolicy.BoneRule boneRule(int modelIndex, int localBone) {
        return boneRules[modelIndex][localBone];
    }

    private static boolean equalsMagazine(String value) {
        return "magazine".equalsIgnoreCase(value);
    }

    public ModelPlan model(int modelIndex) {
        return modelIndex < 0 || modelIndex >= models.length ? null : models[modelIndex];
    }

    public ModuleVisualState.TransparentEntry transparentEntry(int drawIndex) {
        return drawIndex < 0 || drawIndex >= transparentEntries.length ? null : transparentEntries[drawIndex];
    }

    public Set<String> occupiedSlots() {
        return occupiedSlots;
    }
}
