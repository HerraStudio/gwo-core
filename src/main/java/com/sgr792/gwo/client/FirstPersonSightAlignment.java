package com.sgr792.gwo.client;

import static com.sgr792.gwo.client.render.context.GunDisplayContext.isFirstPerson;

import com.sgr792.gwo.client.animation.GunAnimationCache;
import com.sgr792.gwo.client.animation.AnimationPose;
import com.sgr792.gwo.client.animation.GunAnimationHandler;
import com.sgr792.gwo.client.animation.GunSprintingHandler;
import com.sgr792.gwo.client.animation.RuntimeGunState;
import com.sgr792.gwo.client.camera.GunCameraRig;
import com.sgr792.gwo.client.camera.GunCameraSystem;
import com.sgr792.gwo.client.camera.GunWeaponStatus;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.client.render.context.GunRenderSession;
import com.sgr792.gwo.client.render.context.ModuleRenderPlan;
import com.sgr792.gwo.client.render.SightPoseTransition;
import com.sgr792.gwo.client.render.SightCalibrationPose;
import com.sgr792.gwo.client.render.SightCalibrationGate;
import com.sgr792.gwo.client.render.WeaponAimReference;
import com.sgr792.gwo.client.runtime.ClientModuleTreeCache;
import com.sgr792.gwo.client.runtime.RuntimeBonePoseCache;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.modular.ModuleTree;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Owns first-person sight alignment, authored calibration and reticle lookup caches. */
final class FirstPersonSightAlignment {
    private static final Map<GltfModelCache.BakedGltfModel, Map<String, Float>> AIM_TAIL_ANCHOR_X_CACHE =
            new IdentityHashMap<>();
    private static final Matrix4f sightPoseFrom = new Matrix4f();
    private static final Matrix4f sightPoseCurrent = new Matrix4f();
    private static CalibrationKeys lastKeys;

    // Only strings survive the frame. Never retain a session, stack, sampler or level here.
    private record CalibrationKeys(String item, String modules, String sight, String reticle,
                                   String align, String focus, String transition, String optic, String canted) {}

    private static final SightPoseTransition SIGHT_POSE_TRANSITION = new SightPoseTransition();
    private static final SightCalibrationPose SIGHT_CALIBRATION = new SightCalibrationPose();
    private static final ReticleMatrixFrameCache RETICLE_MATRIX_CACHE = new ReticleMatrixFrameCache();

    private FirstPersonSightAlignment() {}

    // Preserve the two existing invalidation boundaries: finite actions must not
    // discard stable optical calibration or the cached authored ADS endpoint.
    static void clearCalibration() {
        RETICLE_MATRIX_CACHE.clear();
        AIM_TAIL_ANCHOR_X_CACHE.clear();
        SIGHT_CALIBRATION.clear();
        lastKeys = null;
    }

    static void invalidateDynamicPose() {
        RETICLE_MATRIX_CACHE.clear();
    }

    static boolean applyReticleAnchor(PoseStack poseStack, GunRenderContext renderContext,
                                              GunDefinition.DisplayTransform transform,
                                              JmeBonePoseSampler sampler) {
        if (!isFirstPerson(renderContext.displayContext())) return false;
        String reticleNode = GunWeaponStatus.INSTANCE.reticleNode();
        Matrix4f reticle = reticleNode == null || reticleNode.isBlank()
                ? null : reticleMatrix(renderContext, sampler, reticleNode);
        GunDefinition.AimReferenceSettings aimReference = renderContext.definition().aimReference();
        Matrix4f align = null;
        Matrix4f focus = null;
        if (aimReference != null && aimReference.enabled()) {
            align = markerMatrix(renderContext, aimReference.alignNode(), null, true);
            String preferredFocusNode = renderContext.moduleRenderPlan() == null ? null
                    : renderContext.moduleRenderPlan().preferredMarkerNode(
                            aimReference.focusNode(), "barrel", "muzzle");
            focus = markerMatrix(renderContext, aimReference.focusNode(), preferredFocusNode, true);
        }
        boolean hasAimReference = align != null && focus != null;
        if (reticle == null && !hasAimReference) return false;
        String visualAnchor = GunCameraRig.visualAnchorNode(sampler, transform);
        Matrix4f resolvedFrom = visualAnchor == null ? null
                : markerMatrix(renderContext, visualAnchor, true);
        Matrix4f from = resolvedFrom == null ? new Matrix4f() : resolvedFrom;
        float aim = sightAimWeight(renderContext.partialTick());
        GunWeaponStatus weaponStatus = GunWeaponStatus.INSTANCE;
        boolean cantedAdsBase = AimTransitionLifecycle.usesIndependentCantedAdsBase(
                weaponStatus.isCantedPoseLifecycle(), weaponStatus.isOpticAiming());
        float cantedProgress = RuntimeGunState.cantedAimProgress(renderContext.partialTick());
        boolean directCantedToOptic = weaponStatus.usesProgrammaticOpticAdsDepth();
        boolean liveCantedCalibration = AimTransitionLifecycle.usesLiveCantedCalibrationTarget(
                cantedAdsBase, RuntimeGunState.cantedAimSettled());
        CalibrationKeys keys = calibrationKeys(renderContext, hasAimReference ? aimReference : null);
        String calibrationKey = cantedAdsBase ? keys.canted() : keys.optic();
        if (liveCantedCalibration) {
            // A previous entry may have a different animated basis. Never reuse it at the
            // live-to-stable boundary, or capture the spring's first overshoot as its endpoint.
            SIGHT_CALIBRATION.invalidate(calibrationKey);
        }
        var activeAction = GunAnimationHandler.INSTANCE.activeSightCalibrationAction();
        String activeState = activeAction == null ? "" : activeAction.clipName();
        String activeLogicalState = activeAction == null ? "" : activeAction.logicalState();
        float activeProgress = activeAction == null ? 1.0F : activeAction.progress();
        float sprint = GunSprintingHandler.INSTANCE.progress(renderContext.partialTick());
        boolean stableCalibration = SightCalibrationGate.canCapture(
                aim, activeState, activeProgress, sprint);
        boolean provisionalCalibration = SightCalibrationGate.canUseProvisional(aim, activeState, sprint);
        Matrix4f desired = hasAimReference
                ? WeaponAimReference.alignmentTarget(from, reticle, align, focus)
                : sightAlignmentTarget(from, reticle);
        if (desired == null) {
            if (reticle == null) return false;
            desired = sightAlignmentTarget(from, reticle);
        }
        if (cantedAdsBase || directCantedToOptic) {
            float aimTailX = authoredAimTailAnchorX(renderContext, visualAnchor, from.m30());
            desired.m30(aimTailX);
        }
        // While the cant spring is moving, the reticle target itself is the continuous handoff
        // from the authored ADS endpoint to the independent side-aim basis. Reusing the ordinary
        // optic correction here pins the weapon at the old ADS position; capturing a new canted
        // correction early bakes a transitional frame. Follow the live target until the spring
        // settles, then let the stable canted key own later action/recoil calibration.
        Matrix4f calibrated;
        if (!cantedAdsBase) {
            ensureAuthoredOpticCalibration(renderContext, calibrationKey, visualAnchor, reticleNode);
        }
        if (directCantedToOptic) {
            // Keep the authored ADS layer, not a permanent lock onto the animated reticle.
            // An isolated endpoint also covers fire -> handoff -> reload without an idle frame.
            calibrated = SIGHT_CALIBRATION.alignedHandoffView(
                    calibrationKey, from, desired, cantedProgress, stableCalibration);
        } else {
            calibrated = liveCantedCalibration ? new Matrix4f(desired)
                    : SIGHT_CALIBRATION.alignedView(calibrationKey, from,
                            desired, stableCalibration, provisionalCalibration);
        }
        boolean calibrationIsProvisional = !directCantedToOptic && !liveCantedCalibration
                && SIGHT_CALIBRATION.isProvisional(calibrationKey);
        float provisionalRelease = calibrationIsProvisional
                ? SightCalibrationGate.provisionalReleaseWeight(
                        activeState, activeLogicalState, activeProgress,
                        activeAction != null && activeAction.hasQueuedSegment())
                : 0.0F;
        if (calibrationIsProvisional) {
            float release = provisionalRelease;
            if (release > 0.0F) {
                calibrated = blendTransform(calibrated, desired, release);
            }
        }
        Matrix4f target = updateSightPoseTarget(keys.transition(), calibrated, aim);
        float weight = aim * aim * (3.0F - 2.0F * aim);
        Matrix4f blended = blendTransform(from, target, weight);
        poseStack.mulPose(blended.invert());
        return true;
    }

    private static Matrix4f markerMatrix(GunRenderContext renderContext, String markerName, boolean markerSpace) {
        return markerMatrix(renderContext, markerName, null, markerSpace);
    }

    static Vector3f cantedAimPivot(GunRenderContext renderContext) {
        if (renderContext == null || renderContext.definition() == null
                || Math.abs(RuntimeGunState.cantedAimPoseProgress(renderContext.partialTick())) <= 0.00001F) return null;
        GunDefinition.CantedAimSettings settings = renderContext.definition().cantedAim();
        if (settings == null || !settings.enabled()) return new Vector3f();
        Matrix4f pivot = markerMatrix(renderContext, settings.pivotNode(), true);
        return pivot == null ? new Vector3f() : pivot.getTranslation(new Vector3f());
    }

    private static float authoredAimTailAnchorX(GunRenderContext renderContext,
                                                 String visualAnchor,
                                                 float fallback) {
        if (renderContext == null || renderContext.model() == null
                || renderContext.animationSet() == null
                || visualAnchor == null || visualAnchor.isBlank()) return fallback;
        String clipName = renderContext.definition().animationClip(GunAnimationHandler.AIM_IN);
        GunAnimationCache.Clip clip = clipName == null || clipName.isBlank()
                ? null : renderContext.animationSet().exactClip(clipName);
        if (clip == null) return fallback;
        Map<String, Float> modelCache = AIM_TAIL_ANCHOR_X_CACHE.computeIfAbsent(
                renderContext.model(), ignored -> new HashMap<>());
        String key = clipName + "|" + visualAnchor;
        Float cached = modelCache.get(key);
        if (cached != null) return cached;
        AnimationPose tailPose = renderContext.model().hasNativePose()
                ? AnimationPose.runtime(renderContext.model(), renderContext.animationSet(),
                    new com.sgr792.gwo.client.runtime.RuntimePoseGraph.Graph(
                        new com.sgr792.gwo.client.runtime.RuntimePoseGraph.BaseNode(clipName, clip.length(), false), java.util.List.of()))
                : new AnimationPose(renderContext.model(), clip, clip.length());
        JmeBonePoseSampler tailSampler = JmeBonePoseSampler.create(renderContext.model(), tailPose);
        Matrix4f marker = tailSampler.markerGlobal(visualAnchor);
        float resolved = marker == null ? fallback : marker.m30();
        if (!Float.isFinite(resolved)) resolved = fallback;
        modelCache.put(key, resolved);
        return resolved;
    }

    private static void ensureAuthoredOpticCalibration(GunRenderContext context, String key,
                                                       String visualAnchor, String reticleNode) {
        if (SIGHT_CALIBRATION.hasStable(key) || context.model() == null
                || context.animationSet() == null || visualAnchor == null) return;
        String clipName = context.definition().animationClip(GunAnimationHandler.AIM_IN);
        if (clipName == null || clipName.isBlank()) return;
        GunAnimationCache.Clip clip = context.animationSet().exactClip(clipName);
        if (clip == null) return;
        var graph = com.sgr792.gwo.client.runtime.RuntimePoseGraph.opticReference(
                context.definition(), context.animationSet(),
                com.sgr792.gwo.client.runtime.PoseConditionStateView.from(context.stack(), context.definition()));
        // No definition is passed to the sampler: the reference must never apply live cant.
        AnimationPose referencePose = AnimationPose.runtime(context.model(), context.animationSet(), graph);
        JmeBonePoseSampler reference = JmeBonePoseSampler.create(context.model(), referencePose);
        Function<String, Matrix4f> root = node -> node == null || node.isBlank()
                || !reference.hasBone(node) ? null
                : reference.markerGlobal(node);
        Matrix4f from = root.apply(visualAnchor);
        if (from == null) return;
        ModuleRenderPlan plan = context.moduleRenderPlan();
        String sight = GunWeaponStatus.INSTANCE.activeSightId();
        ReticleSource source = sight == null ? null
                : reticleSourceFor(context, GunWeaponStatus.INSTANCE, sight);
        String preferred = source == null || source.unit() == null ? null : source.unit().nodeId();
        Matrix4f reticle = authoredMarker(plan, root, reticleNode, preferred);
        GunDefinition.AimReferenceSettings settings = context.definition().aimReference();
        Matrix4f desired = null;
        if (settings != null && settings.enabled()) {
            Matrix4f align = authoredMarker(plan, root, settings.alignNode(), null);
            String focusOwner = plan == null ? null
                    : plan.preferredMarkerNode(settings.focusNode(), "barrel", "muzzle");
            Matrix4f focus = authoredMarker(plan, root, settings.focusNode(), focusOwner);
            desired = WeaponAimReference.alignmentTarget(from, reticle, align, focus);
        }
        if (desired == null && reticle != null) desired = sightAlignmentTarget(from, reticle);
        SIGHT_CALIBRATION.captureCompleteReference(key, from, desired);
    }

    private static Matrix4f authoredMarker(ModuleRenderPlan plan, Function<String, Matrix4f> root,
                                           String node, String preferred) {
        if (node == null || node.isBlank()) return null;
        if (plan == null) return root.apply(node);
        var marker = preferred == null ? plan.resolveMarker(node, null, true, root)
                : plan.resolveMarkerModuleFirst(node, preferred, true, root);
        return marker == null ? null : marker.matrix();
    }

    private static Matrix4f markerMatrix(GunRenderContext renderContext, String markerName,
                                         String preferredNodeId, boolean markerSpace) {
        if (renderContext == null || markerName == null || markerName.isBlank()) return null;
        var marker = com.sgr792.gwo.client.render.context.RenderGraphMarkerResolver.resolve(
                renderContext.firstPersonGunContext(), renderContext.poseSampler(), markerName,
                preferredNodeId, markerSpace);
        return marker == null ? null : marker.matrix();
    }

    static float sightAimWeight(float partialTick) {
        GunWeaponStatus status = GunWeaponStatus.INSTANCE;
        float optic = GunCameraSystem.renderedAimProgress(partialTick);
        if (status.isCantedPoseLifecycle() || RuntimeGunState.cantedAimVisible()) {
            float canted = RuntimeGunState.cantedAimProgress(partialTick);
            return Math.clamp(optic + canted, 0.0F, 1.0F);
        }
        return optic;
    }

    static ReticleSource reticleSourceFor(GunRenderContext renderContext, GunWeaponStatus status,
                                                  String activeSight) {
        ClientModuleTreeCache.Snapshot modules = renderContext.modules();
        ModuleTree.Unit unit = modules.sight(activeSight);
        GunDefinition.ModuleDefinition module = renderContext.definition().moduleTree().modules()
                .get(unit == null ? activeSight : unit.moduleId());
        if (module == null) return null;
        String node = status.reticleNode();
        if (node == null || node.isBlank()) {
            node = module.states().getOrDefault("reticle_node", "");
        }
        return node == null || node.isBlank() ? null : new ReticleSource(unit, module, node);
    }

    record ReticleSource(ModuleTree.Unit unit, GunDefinition.ModuleDefinition module, String reticleNode) {}

    private static Matrix4f sightAlignmentTarget(Matrix4f cameraAnchor, Matrix4f reticle) {
        Vector3f cameraPosition = cameraAnchor.getTranslation(new Vector3f());
        Vector3f reticlePosition = reticle.getTranslation(new Vector3f());
        Quaternionf reticleRotation = reticle.getUnnormalizedRotation(new Quaternionf()).normalize();
        // The sight point corrects the visual aim line, but it is not the game-camera
        // position. gwo models use +X as forward, so keep X from the camera anchor and only take the
        // reticle's Y/Z screen alignment.
        return new Matrix4f().translationRotate(
                new Vector3f(cameraPosition.x, reticlePosition.y, reticlePosition.z),
                reticleRotation);
    }

    private static Matrix4f updateSightPoseTarget(String key, Matrix4f target, float aimProgress) {
        long now = System.nanoTime();
        GunWeaponStatus status = GunWeaponStatus.INSTANCE;
        float switchWeight = status.hasHybridSight()
                ? SIGHT_POSE_TRANSITION.updateSwitchWeight(
                        key, aimProgress, status.hybridViewTransitionSeconds(), now)
                : SIGHT_POSE_TRANSITION.updateSwitchWeight(key, aimProgress, now);
        if (switchWeight <= 0.0F) {
            sightPoseFrom.set(sightPoseCurrent);
        } else if (switchWeight >= 1.0F) {
            sightPoseFrom.set(target);
            sightPoseCurrent.set(target);
        } else {
            sightPoseCurrent.set(blendTransform(sightPoseFrom, target, switchWeight));
        }
        return sightPoseCurrent;
    }

    private static CalibrationKeys calibrationKeys(GunRenderContext renderContext,
                                                    GunDefinition.AimReferenceSettings reference) {
        ClientModuleTreeCache.Snapshot modules = renderContext.modules();
        String signature = modules == null ? "" : modules.signature();
        String item = GunData.identityId(renderContext.stack());
        String sight = GunWeaponStatus.INSTANCE.activeSightId();
        String reticle = GunWeaponStatus.INSTANCE.reticleNode();
        String align = reference == null ? null : reference.alignNode();
        String focus = reference == null ? null : reference.focusNode();
        CalibrationKeys keys = lastKeys;
        if (keys != null && Objects.equals(item, keys.item()) && Objects.equals(signature, keys.modules())
                && Objects.equals(sight, keys.sight()) && Objects.equals(reticle, keys.reticle())
                && Objects.equals(align, keys.align()) && Objects.equals(focus, keys.focus())) return keys;
        String transition = item + "|" + signature + "|" + sight + "|" + reticle;
        String base = reference == null ? transition : transition + "|" + align + "|" + focus;
        lastKeys = new CalibrationKeys(item, signature, sight, reticle, align, focus, transition,
                base + "|optic_ads", base + "|canted_ads_base");
        return lastKeys;
    }

    private static Matrix4f reticleMatrix(GunRenderSession session, GunRenderContext renderContext, JmeBonePoseSampler sampler,
                                          ReticleSource source) {
        String reticleNode = source.reticleNode();
        ModuleTree.Unit unit = source.unit();
        GunDefinition.ModuleDefinition module = source.module();
        String unitKey = unit == null ? "" : unit.nodeId();
        String moduleKey = module == null ? "" : module.id();
        String cacheKey = GunData.identityId(renderContext.stack())
                + "|" + GunData.modifyId(renderContext.stack())
                + "|" + unitKey
                + "|" + moduleKey
                + "|" + reticleNode
                + "|" + System.identityHashCode(sampler);
        Matrix4f cached = RETICLE_MATRIX_CACHE.get(RuntimeBonePoseCache.frameIndex(), cacheKey);
        if (cached != null) {
            return cached;
        }
        Matrix4f resolvedMatrix = null;
        if (unit != null && module != null) {
            resolvedMatrix = session.resolveMarkerMatrix(reticleNode, unit.nodeId(), true, unit);
        }
        if (resolvedMatrix == null) {
            resolvedMatrix = session.resolveMarkerMatrix(reticleNode, null, true, null);
        }
        if (resolvedMatrix != null) {
            RETICLE_MATRIX_CACHE.put(RuntimeBonePoseCache.frameIndex(), cacheKey, resolvedMatrix);
            return new Matrix4f(resolvedMatrix);
        }
        return null;
    }

    private static Matrix4f reticleMatrix(GunRenderContext renderContext, JmeBonePoseSampler sampler,
                                          String reticleNode) {
        GunRenderSession session = renderContext.session();
        String activeSight = GunWeaponStatus.INSTANCE.activeSightId();
        if (activeSight != null && !activeSight.isBlank() && !"none".equalsIgnoreCase(activeSight)) {
            ReticleSource source = reticleSourceFor(renderContext, GunWeaponStatus.INSTANCE, activeSight);
            if (source != null) {
                Matrix4f matrix = reticleMatrix(session, renderContext, sampler,
                        new ReticleSource(source.unit(), source.module(), reticleNode));
                if (matrix != null) return matrix;
            }
        }
        return session.resolveMarkerMatrix(reticleNode, null, true, null);
    }

    private static final class ReticleMatrixFrameCache {
        private long frame = Long.MIN_VALUE;
        private String key = "";
        private Matrix4f matrix;

        private Matrix4f get(long nextFrame, String nextKey) {
            if (nextFrame == frame && nextKey != null && nextKey.equals(key) && matrix != null) {
                return new Matrix4f(matrix);
            }
            return null;
        }

        private void put(long nextFrame, String nextKey, Matrix4f nextMatrix) {
            frame = nextFrame;
            key = nextKey == null ? "" : nextKey;
            matrix = nextMatrix == null ? null : new Matrix4f(nextMatrix);
        }

        private void clear() {
            frame = Long.MIN_VALUE;
            key = "";
            matrix = null;
        }
    }

    private static Matrix4f blendTransform(Matrix4f from, Matrix4f to, float weight) {
        float t = Math.clamp(weight, 0.0F, 1.0F);
        Vector3f position = from.getTranslation(new Vector3f())
                .lerp(to.getTranslation(new Vector3f()), t);
        Quaternionf rotation = from.getUnnormalizedRotation(new Quaternionf()).normalize()
                .slerp(to.getUnnormalizedRotation(new Quaternionf()).normalize(), t);
        return new Matrix4f().translationRotate(position, rotation);
    }

}
