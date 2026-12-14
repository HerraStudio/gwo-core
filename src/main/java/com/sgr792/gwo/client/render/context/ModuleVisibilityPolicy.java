package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.modular.SightIdMatcher;
import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.animation.GunAnimationHandler;
import com.sgr792.gwo.client.camera.GunWeaponStatus;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.ModuleTree;
import java.util.List;

/**
 * Centralizes visibility decisions that belong to modular weapon parts.
 *
 * <p>The renderer remains responsible for submitting geometry. This policy only decides whether
 * authored module nodes participate in a given render context.</p>
 */
public final class ModuleVisibilityPolicy {
    private static final BoneRuleMatchCache RULE_MATCHES = new BoneRuleMatchCache();
    private static final BoneRuleMatchCache MODEL_PARTS = new BoneRuleMatchCache();

    private ModuleVisibilityPolicy() {
    }

    /** Structural rules are tied to a module definition and its loaded skeleton. Action, ADS and ammo stay live. */
    public record BoneRule(boolean hidden, boolean hideInPreview, boolean magazineInHand,
                           boolean sightLens, boolean forceVisible) {
        public boolean hidden(boolean preview, boolean hideMagazine, boolean hideLens) {
            return hidden || preview && hideInPreview || hideMagazine && magazineInHand || hideLens && sightLens;
        }
    }

    public static BoneRule[] compileRules(ModuleRenderInstance instance, List<String> names) {
        var module = instance.module();
        var model = instance.model();
        var visual = instance.visualState();
        String root = module.states().containsKey(MagazineInHandVisibility.VISIBLE_ACTIONS_KEY)
                ? MagazineInHandVisibility.magazineRoot(module.states()) : "";
        BoneRule[] result = new BoneRule[names.size()];
        for (int i = 0; i < result.length; i++) {
            String name = names.get(i);
            boolean hidden = !includesModelPart(module, name, model)
                    || matchesConfiguredBone(module, "hide_bones", name, model)
                    || visual != null && visual.sightOverlayMeshBone(name, model);
            boolean magazine = MagazineInHandVisibility.inSubtree(name, root, bone -> {
                var node = model.nodeInfo(bone);
                return node == null ? null : node.parent();
            });
            result[i] = new BoneRule(hidden, hideInModifyScreen(true, module, name, model), magazine,
                    visual != null && visual.sightLensHideBone(name),
                    matchesConfiguredBone(module, "show_bones", name, model));
        }
        return result;
    }

    public static boolean hideMagazineForAction(GunDefinition.ModuleDefinition module, boolean firstPerson) {
        if (!module.states().containsKey(MagazineInHandVisibility.VISIBLE_ACTIONS_KEY)) return false;
        var action = firstPerson ? GunAnimationHandler.INSTANCE.activeTransientFirstPersonAction() : null;
        return !MagazineInHandVisibility.visibleForConfiguredAction(module.states(), firstPerson,
                action == null ? "" : action.logicalState(), action == null ? "" : action.clipName());
    }

    /** Optional bone subtrees and mesh groups owned by this instance of a shared model. */
    public static boolean includesModelPart(GunDefinition.ModuleDefinition module, String name,
                                            GltfModelCache.BakedGltfModel model) {
        if (module == null) return true;
        String roots = module.states().getOrDefault("model_part", "");
        if (roots.isBlank()) return true;
        return MODEL_PARTS.matches(model, roots, name, (node, root) ->
                com.sgr792.gwo.client.render.TransparentNodeMatcher.matchesPathSegment(node, root)
                        || GunSlotVisibilityState.boneMatchesRule(node, root, model));
    }

    public static boolean matchesConfiguredBone(GunDefinition.ModuleDefinition module,
                                                String stateKey,
                                                String boneName,
                                                GltfModelCache.BakedGltfModel model) {
        if (module == null || boneName == null || boneName.isBlank()) return false;
        String configured = module.states().getOrDefault(stateKey, "");
        if (configured.isBlank()) return false;
        return RULE_MATCHES.matches(model, configured, boneName,
                (bone, rule) -> GunSlotVisibilityState.boneMatchesRule(bone, rule, model));
    }

    public static boolean hideInModifyScreen(boolean modifyScreenRender,
                                             GunDefinition.ModuleDefinition module,
                                             String boneName,
                                             GltfModelCache.BakedGltfModel model) {
        return modifyScreenRender
                && matchesConfiguredBone(module, "modify_screen_hide_bones", boneName, model);
    }

    public static boolean hideMagazineInHand(GunDefinition.ModuleDefinition module,
                                             GunRenderContext renderContext,
                                             String boneName,
                                             GltfModelCache.BakedGltfModel model) {
        if (module == null || renderContext == null || model == null
                || !module.states().containsKey(MagazineInHandVisibility.VISIBLE_ACTIONS_KEY)) {
            return false;
        }
        boolean firstPerson = renderContext.firstPerson();
        var active = firstPerson
                ? GunAnimationHandler.INSTANCE.activeTransientFirstPersonAction()
                : null;
        String logicalState = active == null ? "" : active.logicalState();
        String clipName = active == null ? "" : active.clipName();
        if (renderContext.renderObject() != null) {
            return renderContext.renderObject().magazineVisibility().shouldHide(
                    renderContext, module.states(), model, boneName, firstPerson, logicalState, clipName,
                    name -> {
                        GltfModelCache.NodeInfo info = model.nodeInfo(name);
                        return info == null ? null : info.parent();
                    });
        }
        return MagazineInHandVisibility.shouldHide(module.states(), boneName, firstPerson,
                logicalState, clipName, name -> {
                    GltfModelCache.NodeInfo info = model.nodeInfo(name);
                    return info == null ? null : info.parent();
                });
    }

    public static boolean hideSightLens(ModuleTree.Unit unit,
                                        GunDefinition.ModuleDefinition module,
                                        ModuleVisualState visualState,
                                        String boneName) {
        if (module == null || boneName == null || boneName.isBlank()
                || visualState == null || !visualState.sightLensHideBone(boneName)) return false;
        return hideLensWhileAiming(unit, module);
    }

    public static boolean hideLensWhileAiming(ModuleTree.Unit unit, GunDefinition.ModuleDefinition module) {
        return activeSightModule(unit, module) && GunWeaponStatus.INSTANCE.aimingProgress() > 0.01F;
    }

    public static boolean activeSightModule(ModuleTree.Unit unit,
                                            GunDefinition.ModuleDefinition module) {
        if (module == null) return false;
        var status = GunWeaponStatus.INSTANCE;
        if (unit != null && !status.activeSightNode().isBlank()) {
            return status.activeSightNode().equals(unit.nodeId());
        }
        return matchesActiveSight(status.activeSightId(), unit, module);
    }

    static boolean matchesActiveSight(String activeSight,
                                      ModuleTree.Unit unit,
                                      GunDefinition.ModuleDefinition module) {
        if (activeSight == null || activeSight.isBlank()
                || "none".equalsIgnoreCase(activeSight) || module == null) {
            return false;
        }
        if (unit == null) return matchesSightId(activeSight, module.id());
        String moduleId = unit.moduleId();
        return SightIdMatcher.matchesUnit(activeSight, unit.nodeId(),
                moduleId == null || moduleId.isBlank() ? module.id() : moduleId);
    }

    static boolean matchesSightId(String activeSight, String candidate) {
        return SightIdMatcher.matches(activeSight, candidate);
    }
}
