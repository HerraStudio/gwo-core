package com.sgr792.gwo.client;

import com.sgr792.gwo.client.runtime.RuntimeGunClient;
import com.sgr792.gwo.client.runtime.RuntimeGunTasks;
import com.sgr792.gwo.client.runtime.ReloadMagazineVisual;
import com.sgr792.gwo.modular.IGunView;
import com.sgr792.gwo.modular.GunViews;
import com.sgr792.gwo.item.GunData;
import net.minecraft.world.item.ItemStack;

import static com.sgr792.gwo.client.render.context.GunDisplayContext.isFirstPerson;

import com.sgr792.gwo.client.animation.AnimationPose;
import com.sgr792.gwo.client.animation.GunAnimationHandler;
import com.sgr792.gwo.client.animation.RuntimeBoneVisibility;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.client.render.context.GunSlotVisibilityState;
import com.sgr792.gwo.client.render.context.AmmoSlotLayout;
import com.sgr792.gwo.client.render.context.MagazineInHandVisibility;
import com.sgr792.gwo.client.render.BoneVisibilityRules;
import com.sgr792.gwo.client.runtime.ClientModuleTreeCache;
import com.sgr792.gwo.content.GunDefinition;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import org.joml.Vector3f;

/** Shared bone and cartridge visibility decisions, independent of draw submission. */
final class GunBoneVisibilityPolicy {
    static int renderAmmo(ItemStack stack) {
        int masked = RuntimeGunClient.INSTANCE.tasks().variables()
                .getInt(RuntimeGunTasks.ACTIVE_MASK_MAG_AMMO, Integer.MIN_VALUE);
        if (masked != Integer.MIN_VALUE) {
            return masked;
        }
        IGunView gunView = GunViews.view(stack);
        return gunView == null ? GunData.ammo(stack) : gunView.getAmmoLeft(stack);
    }

    private static final Map<GltfModelCache.BakedGltfModel, Map<String, AmmoBoneScope>> AMMO_BONE_SCOPE_CACHE =
            new IdentityHashMap<>();

    private GunBoneVisibilityPolicy() {}

    static void clearModelCache() {
        AMMO_BONE_SCOPE_CACHE.clear();
    }

    static boolean mixedRigidTriangle(GunDefinition.AnimationVisibility visibility,
                                              GltfModelCache.Triangle triangle) {
        if (visibility == null || !visibility.rigidBoneRendering() || !visibility.skipMixedBoneTriangles()) {
            return false;
        }
        return triangle.dominantJoint() < 0;
    }

    static boolean shouldScaleBoneToZero(String boneName, VisibilityContext visibility) {
        return visibility != null
                && visibility.rules() != null
                && visibility.rules().enabled()
                && visibility.rules().scaleHiddenBonesToZero()
                && hiddenBone(boneName, visibility);
    }

    static boolean hiddenByAnimation(GunDefinition.AnimationVisibility visibility,
                                             GltfModelCache.Triangle source,
                                             GltfModelCache.Vertex a, GltfModelCache.Vertex b, GltfModelCache.Vertex c) {
        if (visibility == null || !visibility.enabled()) return false;
        return hiddenByAnimation(visibility, a.position())
                || hiddenByAnimation(visibility, b.position())
                || hiddenByAnimation(visibility, c.position())
                || stretchedByAnimation(visibility, source.a(), source.b(), a, b)
                || stretchedByAnimation(visibility, source.b(), source.c(), b, c)
                || stretchedByAnimation(visibility, source.c(), source.a(), c, a);
    }

    static boolean hiddenByAnimation(GunDefinition.AnimationVisibility visibility, Vector3f position) {
        float distance = visibility.hidePositionDistance();
        return distance > 0.0F && (Math.abs(position.x) > distance
                || Math.abs(position.y) > distance
                || Math.abs(position.z) > distance);
    }

    private static boolean stretchedByAnimation(GunDefinition.AnimationVisibility visibility,
                                                GltfModelCache.Vertex sourceA, GltfModelCache.Vertex sourceB,
                                                GltfModelCache.Vertex animatedA, GltfModelCache.Vertex animatedB) {
        float originalLength = new Vector3f(sourceA.position()).sub(sourceB.position()).length();
        float animatedLength = new Vector3f(animatedA.position()).sub(animatedB.position()).length();
        return visibility.maxTriangleEdge() > 0.0F
                && animatedLength > visibility.maxTriangleEdge()
                && animatedLength > Math.max(originalLength * visibility.maxEdgeStretch(), originalLength + 0.25F);
    }

    static boolean hiddenByBoneRule(GltfModelCache.Triangle triangle,
                                            VisibilityContext visibility) {
        if (visibility.rules() == null || !visibility.rules().enabled()) return false;
        return hiddenByBoneRule(triangle.a(), visibility)
                || hiddenByBoneRule(triangle.b(), visibility)
                || hiddenByBoneRule(triangle.c(), visibility);
    }

    static boolean hiddenByBoneRule(GltfModelCache.Vertex vertex, VisibilityContext visibility) {
        for (int i = 0; i < 4; i++) {
            if (vertex.weights()[i] <= 0.001F) continue;
            int jointIndex = vertex.joints()[i];
            if (jointIndex < 0 || jointIndex >= visibility.skin().joints().size()) continue;
            if (hiddenBone(visibility.skin().joints().get(jointIndex), visibility)) {
                return true;
            }
        }
        return false;
    }

    static boolean hiddenSection(int jointIndex, GltfModelCache.Skin skin, VisibilityContext visibility) {
        if (jointIndex < 0 || jointIndex >= skin.joints().size()) return false;
        String boneName = skin.joints().get(jointIndex);
        if (visibility.rules() == null || !visibility.rules().enabled()) return false;
        Integer ammoIndex = ammoBoneIndex(visibility.rules(), boneName);
        if (ammoIndex != null) {
            Boolean hidden = ammoBoneHidden(visibility, boneName, ammoIndex);
            if (hidden != null) {
                return hidden;
            }
        }
        if (RuntimeBoneVisibility.hidden(boneName)) return true;
        return hiddenBone(boneName, visibility);
    }

    static boolean hiddenBone(String boneName, VisibilityContext visibility) {
        if (visibility != null && visibility.rules() != null && visibility.rules().enabled()) {
            Integer ammoIndex = ammoBoneIndex(visibility.rules(), boneName);
            if (ammoIndex != null) {
                Boolean hidden = ammoBoneHidden(visibility, boneName, ammoIndex);
                if (hidden != null) {
                    return hidden;
                }
            }
        }
        return hiddenBoneWithoutAmmo(boneName, visibility);
    }

    /**
     * Root cartridge instances already use explicit ammo-slot occupancy and follow the final
     * animated marker matrix. Applying the generic moved-bone visibility cache here would lock
     * a marker hidden when a reload begins off-screen, even after the animation moves it into
     * the player's hand or tube.
     */
    static boolean hiddenRootCartridgeSlot(AmmoSlotLayout.Slot slot, VisibilityContext visibility,
                                                   GunRenderContext renderContext) {
        if (slot == null) return true;
        String boneName = slot.nodeName();
        if (slot.scope() == AmmoSlotLayout.Scope.MAGAZINE_IN_HAND
                && hiddenRootMagazineInHandCartridge(renderContext)) {
            return true;
        }
        if (visibility == null) return false;
        if (!visibility.firstPerson() && visibility.rules() != null && visibility.rules().enabled()
                && !visibility.rules().firstPersonOnlyBones().isEmpty()
                && BoneVisibilityRules.inConfiguredSubtree(boneName,
                Set.copyOf(visibility.rules().firstPersonOnlyBones()), name -> {
                    GltfModelCache.NodeInfo node = visibility.model() == null
                            ? null : visibility.model().nodeInfo(name);
                    return node == null ? null : node.parent();
                })) {
            return true;
        }
        if (RuntimeBoneVisibility.shown(boneName)) return false;
        if (RuntimeBoneVisibility.hidden(boneName)) return true;
        Boolean slotVisibility = gunBoneSlotVisibility(boneName, visibility);
        if (slotVisibility != null) return slotVisibility;
        return visibility.rules() != null && visibility.rules().enabled()
                && visibility.rules().hideBones().contains(boneName);
    }

    private static boolean hiddenRootMagazineInHandCartridge(GunRenderContext renderContext) {
        if (renderContext == null || renderContext.definition() == null) return false;
        Map<String, String> states = renderContext.definition().ammoSlotStates();
        if (states == null || !states.containsKey(MagazineInHandVisibility.VISIBLE_ACTIONS_KEY)) return false;
        boolean firstPerson = isFirstPerson(renderContext.displayContext());
        com.sgr792.gwo.client.runtime.RuntimeAnimationChannelHandler.Sequence active = firstPerson
                ? GunAnimationHandler.INSTANCE.activeTransientFirstPersonAction()
                : null;
        String logicalState = active == null ? "" : active.logicalState();
        String clipName = active == null ? "" : active.clipName();
        return !MagazineInHandVisibility.visibleForConfiguredAction(
                states, firstPerson, logicalState, clipName);
    }

    static boolean hiddenBoneWithoutAmmo(String boneName, VisibilityContext visibility) {
        if (visibility != null && !visibility.firstPerson()
                && visibility.rules() != null
                && visibility.rules().enabled()
                && !visibility.rules().firstPersonOnlyBones().isEmpty()) {
            String cacheKey = "first_person_only|" + boneName;
            boolean firstPersonOnly = visibility.hiddenBoneCache().computeIfAbsent(cacheKey,
                    ignored -> BoneVisibilityRules.inConfiguredSubtree(boneName,
                            Set.copyOf(visibility.rules().firstPersonOnlyBones()),
                            name -> {
                                GltfModelCache.NodeInfo node = visibility.model() == null
                                        ? null : visibility.model().nodeInfo(name);
                                return node == null ? null : node.parent();
            }));
            if (firstPersonOnly) return true;
        }
        if (RuntimeBoneVisibility.shown(boneName)) return false;
        if (RuntimeBoneVisibility.hidden(boneName)) return true;
        Boolean slotVisibility = gunBoneSlotVisibility(boneName, visibility);
        if (slotVisibility != null) {
            return slotVisibility;
        }
        if (visibility == null || visibility.rules() == null || !visibility.rules().enabled()) return false;
        if (visibility.sampler() != null && visibility.sampler().nativeBacked()) {
            if (visibility.rules().hideBones().contains(boneName)) return true;
            if (visibility.rules().matchesBone(boneName) && visibility.rules().hideBoneMoveDistance() > 0)
                com.sgr792.gwo.client.render.gpu.NativeMovementVisibility.defer(boneName, visibility.rules().hideBoneMoveDistance());
            return false;
        }
        return visibility.hiddenBoneCache().computeIfAbsent(VisibilityCacheKeys.animation(boneName), ignored -> {
            if (visibility.rules().hideBones().contains(boneName)) {
                return true;
            }
            if (!visibility.rules().matchesBone(boneName)) {
                return false;
            }
            return boneMovedBeyondVisibilityLimit(visibility.model(), visibility.rules(), visibility.sampler(), boneName);
        });
    }

    private static Boolean gunBoneSlotVisibility(String boneName, VisibilityContext visibility) {
        if (visibility == null) {
            return null;
        }
        if (visibility.slotVisibilityState() != null && !visibility.slotVisibilityState().empty()) {
            String cacheKey = VisibilityCacheKeys.slotState(boneName);
            return visibility.hiddenBoneCache().computeIfAbsent(cacheKey,
                    ignored -> visibility.slotVisibilityState().visibility(boneName, visibility.model()));
        }
        if (visibility.gunBoneVisibility() == null
                || !visibility.gunBoneVisibility().enabled()
                || visibility.gunBoneVisibility().slotRules().isEmpty()) {
            return null;
        }
        String cacheKey = VisibilityCacheKeys.slot(visibility.occupiedSlots().hashCode(), boneName);
        return visibility.hiddenBoneCache().computeIfAbsent(cacheKey, ignored -> {
            boolean hide = false;
            for (Map.Entry<String, GunDefinition.GunBoneSlotVisibility> entry
                    : visibility.gunBoneVisibility().slotRules().entrySet()) {
                boolean occupied = visibility.occupiedSlots().contains(entry.getKey());
                GunDefinition.GunBoneSlotVisibility rule = entry.getValue();
                if (GunSlotVisibilityState.matchesAny(boneName, occupied ? rule.occupiedShow() : rule.emptyShow(), visibility.model())) {
                    return false;
                }
                if (GunSlotVisibilityState.matchesAny(boneName, occupied ? rule.occupiedHide() : rule.emptyHide(), visibility.model())) {
                    hide = true;
                }
            }
            return hide;
        });
    }

    static Set<String> occupiedSlots(ClientModuleTreeCache.Snapshot modules) {
        return modules == null ? Set.of() : modules.visibilitySelectors();
    }

    private static Integer ammoBoneIndex(GunDefinition.AnimationVisibility visibility, String boneName) {
        if (visibility == null) return null;
        return ammoBoneIndex(boneName, visibility.ammoBonePrefix(), visibility.ammoBoneStartIndex());
    }

    private static Boolean ammoBoneHidden(VisibilityContext visibility, String boneName, int ammoIndex) {
        ReloadMagazineVisual magazine = visibility.reloadMagazine();
        if (visibility.firstPerson() && !magazine.root().isBlank()
                && visibility.model() != null && visibility.model().hasAncestor(boneName, magazine.root())) {
            return ammoIndex > magazine.rounds();
        }
        return switch (ammoBoneScope(visibility.model(), boneName)) {
            case MAGAZINE_PRIMARY -> ammoIndex > Math.max(0, visibility.ammo() - 1);
            case MAGAZINE_ANIMATION -> null;
            case CHAMBER -> visibility.ammo() <= 0;
            case OTHER -> ammoIndex > visibility.ammo();
        };
    }

    private static Integer ammoBoneIndex(String boneName, String prefix, int startIndex) {
        if (prefix == null || prefix.isBlank() || boneName == null || !boneName.startsWith(prefix)) return null;
        String suffix = boneName.substring(prefix.length());
        if (suffix.isBlank()) return null;
        try {
            return Integer.parseInt(suffix) - startIndex + 1;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static AmmoBoneScope ammoBoneScope(GltfModelCache.BakedGltfModel model, String boneName) {
        if (model == null || boneName == null || boneName.isBlank()) {
            return AmmoBoneScope.OTHER;
        }
        Map<String, AmmoBoneScope> scopes = AMMO_BONE_SCOPE_CACHE.computeIfAbsent(model, ignored -> new HashMap<>());
        return scopes.computeIfAbsent(boneName, name -> {
            if (model.hasAncestor(name, "j_mag1")) {
                return AmmoBoneScope.MAGAZINE_PRIMARY;
            }
            if (model.hasAncestor(name, "j_mag2")) {
                return AmmoBoneScope.MAGAZINE_ANIMATION;
            }
            if (model.hasAncestor(name, "tag_mag_attach")) {
                return AmmoBoneScope.CHAMBER;
            }
            return AmmoBoneScope.OTHER;
        });
    }

    private enum AmmoBoneScope {
        MAGAZINE_PRIMARY,
        MAGAZINE_ANIMATION,
        CHAMBER,
        OTHER
    }

    private static boolean boneMovedBeyondVisibilityLimit(GltfModelCache.BakedGltfModel model,
                                                          GunDefinition.AnimationVisibility visibility,
                                                          JmeBonePoseSampler sampler,
                                                          String boneName) {
        float distance = visibility.hideBoneMoveDistance();
        if (distance <= 0.0F) return false;
        GltfModelCache.NodeInfo info = model.nodeInfo(boneName);
        if (info == null) return false;
        Vector3f bindPosition = info.globalTransform().getTranslation(new Vector3f());
        Vector3f animatedPosition = sampler.global(boneName).getTranslation(new Vector3f());
        return animatedPosition.distance(bindPosition) > distance;
    }

    record VisibilityContext(GunDefinition.AnimationVisibility rules,
                                     GunDefinition.GunBoneVisibility gunBoneVisibility,
                                     Set<String> occupiedSlots,
                                     GunSlotVisibilityState slotVisibilityState,
                                     GltfModelCache.BakedGltfModel model,
                                     GltfModelCache.Skin skin,
                                     int ammo,
                                     AnimationPose pose,
                                     JmeBonePoseSampler sampler,
                                     Map<String, Boolean> hiddenBoneCache,
                                     boolean firstPerson,
                                     ReloadMagazineVisual reloadMagazine) {
        VisibilityContext(GunDefinition.AnimationVisibility rules,
                          GunDefinition.GunBoneVisibility gunBoneVisibility,
                          Set<String> occupiedSlots, GunSlotVisibilityState slotVisibilityState,
                          GltfModelCache.BakedGltfModel model, GltfModelCache.Skin skin, int ammo,
                          AnimationPose pose, JmeBonePoseSampler sampler,
                          Map<String, Boolean> hiddenBoneCache, boolean firstPerson) {
            this(rules, gunBoneVisibility, occupiedSlots, slotVisibilityState, model, skin, ammo,
                    pose, sampler, hiddenBoneCache, firstPerson, ReloadMagazineVisual.NONE);
        }
    }

}
