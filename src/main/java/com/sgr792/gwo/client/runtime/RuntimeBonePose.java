package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.client.render.context.PoseUpdate;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.animation.AnimationPose;
import com.sgr792.gwo.client.animation.GunAnimationCache;
import com.sgr792.gwo.client.animation.GunAnimationHandler;
import com.sgr792.gwo.content.GunDefinition;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class RuntimeBonePose implements AutoCloseable {
    private NativePoseSession nativeSession;
    private final Map<GltfModelCache.BakedGltfModel, RuntimeBonePose> nativeAttachments = new IdentityHashMap<>();
    private boolean closed;
    // Temporary, opt-in diagnostic. Remove config/gwo-reload-diagnostic.enabled and restart to disable.
    private static final boolean RELOAD_DIAGNOSTIC = java.nio.file.Files.isRegularFile(
            java.nio.file.Path.of("config", "gwo-reload-diagnostic.enabled"));
    private static final org.slf4j.Logger DIAGNOSTIC_LOG = org.slf4j.LoggerFactory.getLogger("GWO-ReloadPose");
    private static int diagnosticCaptures;
    private static final Map<String, ReloadDiagnosticCapture> RELOAD_CAPTURES = new HashMap<>();
    private static final class ReloadDiagnosticCapture {
        StringBuilder frames;
        long startNs, lastReloadNs, lastSampleNs, lastArmSampleNs;
        int rows;
        boolean wasReloading;
        String lastArmState;
    }
    private static final Map<GltfModelCache.BakedGltfModel, Map<StaticLayerKey, StaticClipPose>> STATIC_LAYER_CACHE =
            new IdentityHashMap<>();
    private final GltfModelCache.BakedGltfModel model;
    private AnimationPose sourcePose;
    private GunDefinition definition;
    private GunAnimationCache.AnimationSet animationSet;
    private RuntimeBaseSample baseSample;
    private RuntimeAnimationSnapshot animationSnapshot;
    private boolean runtimeMode;
    private final Map<String, Integer> boneIndices = new HashMap<>();
    private String[] indexedBoneNames = new String[0];
    private GltfModelCache.NodeInfo[] indexedNodes;
    private MutableLocalPose[] indexedBindPoses;
    private Matrix4f[] indexedLocals = new Matrix4f[0];
    private Matrix4f[] indexedGlobals = new Matrix4f[0];
    private Matrix4f[] indexedBindGlobals = new Matrix4f[0];
    private RuntimeBoneRenderStatus[] indexedStatuses = new RuntimeBoneRenderStatus[0];
    private int[] indexedParents = new int[0];
    private int[][] indexedChildren = new int[0][];
    private int[] indexedRoots = new int[0];
    private boolean[] localDirtyScratch = new boolean[0];
    private boolean[] branchDirtyScratch = new boolean[0];
    private FlattenedBonePose flattenedPose = FlattenedBonePose.EMPTY;
    private boolean[] visitedIndexedScratch = new boolean[0];
    private final Map<String, Matrix4f> globals = new HashMap<>();
    private final Map<String, Matrix4f> bindGlobals = new HashMap<>();
    private final Map<String, Matrix4f> bindGlobalSourceCache = new HashMap<>();
    private final Map<String, Matrix4f> bindLocalSourceCache = new HashMap<>();
    private final Map<String, RuntimeBoneRenderStatus> statuses = new HashMap<>();
    private final Map<String, GunAnimationCache.Clip> clipCache = new HashMap<>();
    private final Map<String, GunAnimationCache.Clip> exactClipCache = new HashMap<>();
    private final Map<GunAnimationCache.Clip, IndexedClipChannels> clipAccessCache = new IdentityHashMap<>();
    private final GunAnimationCache.MutableBoneTransform transformScratch = new GunAnimationCache.MutableBoneTransform();
    private final MutableLocalPose mixedPose = new MutableLocalPose();
    private final MutableLocalPose overlayPose = new MutableLocalPose();
    private final MutableLocalPose pairedOverlayPose = new MutableLocalPose();
    private final MutableLocalPose baseReferencePose = new MutableLocalPose();
    private final MutableLocalPose clipStartReferencePose = new MutableLocalPose();
    private final MutableLocalPose followBasePose = new MutableLocalPose();
    private final MutableLocalPose followOverlayPose = new MutableLocalPose();
    private final MutableLocalPose followResultPose = new MutableLocalPose();
    private final Matrix4f followBeforeMatrix = new Matrix4f();
    private final Matrix4f followAfterMatrix = new Matrix4f();
    private final Matrix4f followInverseMatrix = new Matrix4f();
    private final Matrix4f followCurrentTargetMatrix = new Matrix4f();
    private final Matrix4f followTargetMatrix = new Matrix4f();
    private final Matrix4f identityParent = new Matrix4f();
    private String baseClipName;
    private IndexedClipChannels baseClipAccess;
    private float baseTime;
    private RuntimePoseGraph.Graph poseGraph;
    private List<RuntimePoseGraph.LayerNode> runtimeLayers = List.of();
    private List<CompiledLayer> compiledRuntimeLayers = List.of();
    private int structureCompileCount;
    private boolean runtimePoseInitialized;
    private long outputGeneration = 1L;
    private int lastLocalEvaluationCount;
    private int lastGlobalUpdateCount;

    private RuntimeBonePose(GltfModelCache.BakedGltfModel model, AnimationPose sourcePose) {
        this(model, sourcePose, null, null);
    }

    private RuntimeBonePose(GltfModelCache.BakedGltfModel model, AnimationPose sourcePose,
                            GunDefinition definition, GunAnimationCache.AnimationSet animationSet) {
        this(model, sourcePose, definition, animationSet, null);
    }

    private RuntimeBonePose(GltfModelCache.BakedGltfModel model, AnimationPose sourcePose,
                            GunDefinition definition, GunAnimationCache.AnimationSet animationSet,
                            RuntimeBaseSample baseSample) {
        this(model, sourcePose, definition, animationSet, baseSample, null);
    }

    private RuntimeBonePose(GltfModelCache.BakedGltfModel model, AnimationPose sourcePose,
                            GunDefinition definition, GunAnimationCache.AnimationSet animationSet,
                            RuntimeBaseSample baseSample,
                            RuntimeAnimationSnapshot animationSnapshot) {
        this.model = model;
        if(model==null||!model.hasNativePose())initializeBoneIndex();
        update(sourcePose, definition, animationSet, baseSample, animationSnapshot);
    }

    public void update(AnimationPose sourcePose, GunDefinition definition, GunAnimationCache.AnimationSet animationSet,
                       RuntimeBaseSample baseSample) {
        update(sourcePose, definition, animationSet, baseSample, null);
    }

    public void update(AnimationPose sourcePose, GunDefinition definition, GunAnimationCache.AnimationSet animationSet,
                       RuntimeBaseSample baseSample, RuntimeAnimationSnapshot animationSnapshot) {
        if(closed)throw new IllegalStateException("Runtime pose closed");
        boolean nativeRetarget = model != null && model.hasNativePose() && definition == null && sourcePose != null;
        if (nativeRetarget) animationSet = sourcePose.nativeAnimations();
        if(nativeSession!=null&&this.animationSet!=animationSet)throw new IllegalStateException("Native animation set changed without replacing its pose owner");
        this.sourcePose = sourcePose;
        this.definition = definition;
        this.animationSet = animationSet;
        this.baseSample = baseSample;
        this.animationSnapshot = animationSnapshot;
        this.runtimeMode = definition != null && animationSet != null;
        this.poseGraph = runtimeMode ? computePoseGraph() : null;
        if(model!=null&&model.hasNativePose()) {
            if(!runtimeMode && !nativeRetarget)throw new IllegalStateException("Protected model requires an explicit runtime animation graph");
            var graph=nativeRetarget ? sourcePose.nativeGraph() : NativeRuntimePoseGraph.compile(poseGraph,null,this::nativeClipName);
            if(nativeSession==null)nativeSession=new NativePoseSession(()->model.openNativePose(this.animationSet),graph);
            else nativeSession.update(graph);
            structureCompileCount++;outputGeneration++;runtimePoseInitialized=true;return;
        }
        this.baseClipName = poseGraph == null ? null : poseGraph.base().clipName();
        GunAnimationCache.Clip resolvedBaseClip = poseGraph == null ? null : poseGraph.base().resolvedClip();
        this.baseClipAccess = runtimeMode && baseClipName != null
                ? clipAccess(resolvedBaseClip != null ? resolvedBaseClip : clip(baseClipName)) : null;
        this.baseTime = poseGraph == null ? 0.0F : poseGraph.base().timeSeconds();
        this.runtimeLayers = poseGraph == null ? List.of() : poseGraph.layers();
        this.compiledRuntimeLayers = compileRuntimeLayers(this.runtimeLayers);
        this.structureCompileCount++;

            bake();

        if (runtimePoseInitialized) {
            outputGeneration++;
        }
        runtimePoseInitialized = runtimeMode;
        diagnoseReload("structure", null);
    }

    /** Updates numeric pose values without resolving or recompiling the structural graph. */
    public void updateInPlace(PoseUpdate update) {
        if(closed)throw new IllegalStateException("Runtime pose closed");
        if (!runtimeMode || update == null) return;
        if(nativeSession!=null) {nativeSession.update(NativeRuntimePoseGraph.compile(poseGraph,update,this::nativeClipName));outputGeneration++;return;}
        Arrays.fill(localDirtyScratch, false);
        Arrays.fill(branchDirtyScratch, false);
        boolean dirty = markBaseTimeDirty(update.baseTime());
        baseTime = update.baseTime();
        for (int i = 0; i < compiledRuntimeLayers.size(); i++) {
            CompiledLayer layer = compiledRuntimeLayers.get(i);
            if (i < update.layerCount()) {
                dirty |= layer.markDirtyAndUpdate(localDirtyScratch,
                        update.layerTime(i), update.layerWeight(i),
                        update.pairedTime(i), update.pairedWeight(i));
            } else {
                // A finite channel can disappear between structural publication and this
                // render-slot update. Never retain its last sampled weight: doing so pins
                // the entire persistent skin to that animation frame until another action
                // forces a structural rebuild.
                dirty |= layer.markDirtyAndUpdate(localDirtyScratch, 0.0F, 0.0F, 0.0F, 0.0F);
            }
        }
        if (!dirty) {
            lastLocalEvaluationCount = 0;
            lastGlobalUpdateCount = 0;
            diagnoseReload("unchanged", update);
            return;
        }
        compileDirtyBranches();

            bakeRuntimeHierarchy(false);

        outputGeneration++;
        diagnoseReload("numeric", update);
    }

    private void diagnoseReload(String route, PoseUpdate update) {
        if (!RELOAD_DIAGNOSTIC || definition == null || definition.gltfModel() == null) return;
        String resource = definition.gltfModel().toString();
        if (!(resource.contains("desert_eagle") || resource.contains("staccato"))
                || boneIndex("RIGHT_ARM") < 0 || boneIndex("LEFT_ARM") < 0) return;
        ReloadDiagnosticCapture capture = RELOAD_CAPTURES.computeIfAbsent(resource, key -> new ReloadDiagnosticCapture());
        boolean reloading = false;
        for (CompiledLayer layer : compiledRuntimeLayers) {
            if (layer.weight > 0 && layer.layer.stateName() != null
                    && layer.layer.stateName().startsWith("reload")) reloading = true;
        }
        long now = System.nanoTime();
        if (capture.frames == null) {
            if (!reloading || diagnosticCaptures >= 10) return;
            diagnosticCaptures++;
            capture.startNs = now;
            capture.rows = 0;
            capture.lastSampleNs = 0;
            capture.lastArmSampleNs = 0;
            capture.lastArmState = null;
            capture.wasReloading = reloading;
            capture.frames = new StringBuilder(16384);
            capture.frames.append("\nBEGIN model=").append(resource)
                    .append(" pose=").append(System.identityHashCode(this))
                    .append(" capture=").append(diagnosticCaptures)
                    .append(" matrices=column-major local/global; time=monotonic-ms\n");
        }
        if (reloading) capture.lastReloadNs = now;
        if (now - capture.lastReloadNs > 600_000_000L || now - capture.startNs > 12_000_000_000L) {
            DIAGNOSTIC_LOG.info("{}\nEND rows={} capped={}", capture.frames, capture.rows, capture.rows >= 600);
            capture.frames = null;
            return;
        }
        // A pose is visited by several render passes. Bound duplicate sampling while
        // always retaining the action-layer exit, rather than exhausting the cap at startup.
        boolean handoff = capture.wasReloading != reloading;
        capture.wasReloading = reloading;
        if (!handoff && now - capture.lastSampleNs < 8_000_000L) return;
        capture.lastSampleNs = now;
        // Bounded in-memory capture; no disk writes on each render frame.
        if (capture.rows++ >= 600) return;
        StringBuilder diagnosticFrames = capture.frames;
        diagnosticFrames.append("frame ms=").append((now - capture.startNs) / 1_000_000.0)
                .append(" pose=").append(System.identityHashCode(this))
                .append(" route=").append(route).append(" generation=").append(outputGeneration)
                .append(" structure=").append(structureCompileCount)
                .append(" base=").append(baseClipName).append('@').append(baseTime)
                .append(" aim=").append(update == null ? Float.NaN : update.aimProgress())
                .append(" progress=").append(update == null ? Float.NaN : update.actionProgress())
                .append(" empty=").append(update == null ? baseSample != null && baseSample.empty() : update.empty())
                .append(" evaluated=").append(lastLocalEvaluationCount)
                .append(" globals=").append(lastGlobalUpdateCount).append('\n');
        for (CompiledLayer layer : compiledRuntimeLayers) {
            diagnosticFrames.append("layer ").append(layer.layer.graphLayer()).append('/')
                    .append(layer.layer.stateName()).append('/').append(layer.layer.clipName())
                    .append(" t=").append(layer.timeSeconds).append(" w=").append(layer.weight)
                    .append(" pair=").append(layer.layer.pairedClipName()).append('@')
                    .append(layer.pairedTimeSeconds).append(':').append(layer.pairedWeight)
                    .append(" blend=").append(layer.layer.blend()).append(" follow=")
                    .append(layer.followSourceBone).append('\n');
        }
        for (String bone : new String[]{"root", "tag_view", "tag_ads", "arms_root", "RIGHT_ARM", "LEFT_ARM", "tag_weapon"}) {
            int index = boneIndex(bone);
            if (index < 0) continue;
            diagnosticFrames.append("bone ").append(bone).append(" parent=")
                    .append(indexedParents[index] < 0 ? "none" : indexedBoneNames[indexedParents[index]])
                    .append(" local=").append(matrixDiagnostic(indexedLocals[index]))
                    .append(" global=").append(matrixDiagnostic(indexedGlobals[index])).append('\n');
        }
    }

    private static String matrixDiagnostic(Matrix4f matrix) {
        return matrix == null ? "null" : Arrays.toString(matrix.get(new float[16]));
    }

    /** Temporary final-display probe, paired with the bone capture above. */
    public static void diagnoseArmDisplay(GunDefinition definition, String state, float time,
            String leftHolder, String rightHolder, String leftFollow, String rightFollow,
            Matrix4f leftRaw, Matrix4f rightRaw, Matrix4f leftPose, Matrix4f rightPose,
            Matrix4f leftMesh, Matrix4f rightMesh) {
        if (!RELOAD_DIAGNOSTIC || definition == null || definition.gltfModel() == null) return;
        var capture = RELOAD_CAPTURES.get(definition.gltfModel().toString());
        if (capture == null || capture.frames == null || capture.rows > 600) return;
        long now = System.nanoTime();
        boolean stateChanged = !java.util.Objects.equals(state, capture.lastArmState);
        capture.lastArmState = state;
        if (!stateChanged && now - capture.lastArmSampleNs < 8_000_000L) return;
        capture.lastArmSampleNs = now;
        capture.frames.append("display ms=").append((now-capture.startNs)/1_000_000.0)
                .append(" state=").append(state).append(" sample=").append(time)
                .append(" holders=").append(leftHolder).append('/').append(rightHolder)
                .append(" follow=").append(leftFollow).append('/').append(rightFollow).append('\n');
        capture.frames.append("display-left raw=").append(matrixDiagnostic(leftRaw))
                .append(" pose=").append(matrixDiagnostic(leftPose))
                .append(" mesh=").append(matrixDiagnostic(leftMesh)).append('\n');
        capture.frames.append("display-right raw=").append(matrixDiagnostic(rightRaw))
                .append(" pose=").append(matrixDiagnostic(rightPose))
                .append(" mesh=").append(matrixDiagnostic(rightMesh)).append('\n');
    }

    int structureCompileCount() { return structureCompileCount; }

    long outputGeneration() { return outputGeneration; }

    int lastLocalEvaluationCount() { return lastLocalEvaluationCount; }

    int lastGlobalUpdateCount() { return lastGlobalUpdateCount; }

    Matrix4f[] globalStorage() { requireCpuPose();return indexedGlobals; }

    RuntimeBoneRenderStatus[] statusStorage() { requireCpuPose();return indexedStatuses; }

    public static RuntimeBonePose bake(GltfModelCache.BakedGltfModel model, AnimationPose sourcePose) {
        return new RuntimeBonePose(model, sourcePose);
    }

    public static RuntimeBonePose bake(GltfModelCache.BakedGltfModel model, AnimationPose sourcePose,
                                       GunDefinition definition, GunAnimationCache.AnimationSet animationSet) {
        return new RuntimeBonePose(model, sourcePose, definition, animationSet);
    }

    public static RuntimeBonePose bake(GltfModelCache.BakedGltfModel model, AnimationPose sourcePose,
                                       GunDefinition definition, GunAnimationCache.AnimationSet animationSet,
                                       RuntimeBaseSample baseSample) {
        return bake(model, sourcePose, definition, animationSet, baseSample, null);
    }

    public static RuntimeBonePose bake(GltfModelCache.BakedGltfModel model, AnimationPose sourcePose,
                                       GunDefinition definition, GunAnimationCache.AnimationSet animationSet,
                                       RuntimeBaseSample baseSample,
                                       RuntimeAnimationSnapshot animationSnapshot) {
        return new RuntimeBonePose(model, sourcePose, definition, animationSet, baseSample, animationSnapshot);
    }

    public static void clearStaticCaches() {
        STATIC_LAYER_CACHE.clear();
    }
    private String nativeClipName(String name) {
        if(animationSet.exactClip(name)!=null)return name;
        String resolved=definition.animationClip(name);
        return animationSet.exactClip(resolved)==null?null:resolved;
    }
    public boolean nativeBacked(){return nativeSession!=null;}
    public com.sgr792.gwo.media.RuntimePose nativePose(){
        if(nativeSession==null)throw new IllegalStateException("No native pose session");return nativeSession.pose();
    }
    private void requireCpuPose(){if(closed)throw new IllegalStateException("Runtime pose closed");if(nativeSession!=null)throw new IllegalStateException("Protected bone access requires a migrated native render/anchor consumer");}
    /** Children belong to the actual pose owner, including when samplers borrow it from a cache. */
    public RuntimeBonePose nativeAttachment(GltfModelCache.BakedGltfModel target, AnimationPose pose) {
        if (closed) throw new IllegalStateException("Runtime pose closed");
        if (target == null || !target.hasNativePose())
            throw new IllegalArgumentException("Native attachment required");
        var child = nativeAttachments.get(target);
        if (child != null && child.animationSet != pose.nativeAnimations()) {
            child.close();
            nativeAttachments.remove(target);
            child = null;
        }
        if (child == null) {
            if (nativeAttachments.size() >= 8) throw new IllegalStateException("Native attachment instance budget exceeded");
            child = bake(target, pose);
            nativeAttachments.put(target, child);
        } else child.update(pose, null, null, null, null);
        return child;
    }

    @Override public void close(){
        if(closed)return;
        RuntimeException failure = null;
        var children = nativeAttachments.values().iterator();
        while (children.hasNext()) {
            try { children.next().close(); children.remove(); }
            catch (RuntimeException caught) { if (failure == null) failure = caught; else failure.addSuppressed(caught); }
        }
        if (failure != null) throw failure;
        if(nativeSession!=null)nativeSession.close();
        closed=true;
    }

    public boolean hasBone(String boneName) {
        if (closed) throw new IllegalStateException("Runtime pose closed");
        // Existence is public routing metadata, not a request for a CPU pose.
        if (nativeSession != null) return model != null && model.nodeInfo(boneName) != null;
        return status(boneName) != null || globalRef(boneName) != null
                || bindGlobalRef(boneName) != null
                || (model != null && model.nodeInfo(boneName) != null);
    }

    public Matrix4f global(String boneName) {
        RuntimeBoneRenderStatus status = status(boneName);
        if (status != null) return new Matrix4f(status.global());
        Matrix4f matrix = globalRef(boneName);
        return matrix == null ? new Matrix4f() : new Matrix4f(matrix);
    }

    public Matrix4f bindGlobal(String boneName) {
        RuntimeBoneRenderStatus status = status(boneName);
        if (status != null) return new Matrix4f(status.bindGlobal());
        Matrix4f matrix = bindGlobalRef(boneName);
        return matrix == null ? new Matrix4f() : new Matrix4f(matrix);
    }

    public RuntimeBoneRenderStatus status(String boneName) {
        requireCpuPose();
        int index = boneIndex(boneName);
        if (index >= 0) {
            return indexedStatuses[index];
        }
        return statuses.get(boneName);
    }

    public RuntimeBoneRenderStatus status(int boneIndex) {
        requireCpuPose();
        return boneIndex < 0 || boneIndex >= indexedStatuses.length ? null : indexedStatuses[boneIndex];
    }

    public Matrix4f global(int boneIndex) {
        RuntimeBoneRenderStatus status = status(boneIndex);
        if (status != null) return new Matrix4f(status.global());
        Matrix4f matrix = boneIndex < 0 || boneIndex >= indexedGlobals.length ? null : indexedGlobals[boneIndex];
        return matrix == null ? new Matrix4f() : new Matrix4f(matrix);
    }

    public Matrix4f bindGlobal(int boneIndex) {
        RuntimeBoneRenderStatus status = status(boneIndex);
        if (status != null) return new Matrix4f(status.bindGlobal());
        Matrix4f matrix = boneIndex < 0 || boneIndex >= indexedBindGlobals.length ? null : indexedBindGlobals[boneIndex];
        return matrix == null ? new Matrix4f() : new Matrix4f(matrix);
    }

    public FlattenedBonePose flattened() {
        requireCpuPose();
        return flattenedPose;
    }

    public Matrix4f global(String boneName, AnimationPose.BoneVisibility visibility) {
        if (visibility == null || visibility == AnimationPose.BoneVisibility.NONE) {
            return global(boneName);
        }
        if (!visibility.hidden(boneName)) {
            return global(boneName);
        }
        if (runtimeMode) {
            return hiddenGlobal(boneName);
        }
        if (sourcePose != null && sourcePose.animated()) {
            return new Matrix4f(sourcePose.global(boneName, visibility));
        }
        return global(boneName);
    }

    private void bake() {
        if (model == null) return;
        if (runtimeMode) {
            Arrays.fill(localDirtyScratch, true);
            Arrays.fill(branchDirtyScratch, true);
            bakeRuntimeHierarchy(true);
            return;
        }
        for (String nodeName : model.nodeNames()) {
            putBone(nodeName);
        }
        if (model.jmeRuntime() != null) {
            for (var bone : model.jmeRuntime().bones()) {
                if (!globals.containsKey(bone.name())) {
                    putBone(bone.name());
                }
            }
        }
    }

    private void putBone(String boneName) {
        Matrix4f bind = bindGlobalSource(boneName);
        Matrix4f global = globalSource(boneName);
        putBindGlobal(boneName, bind);
        putGlobal(boneName, global);
        RuntimeBoneRenderStatus status = statusForWrite(boneName);
        status.update(global, bind, true);
    }

    /** Positions a static receiver branch without changing its bind matrices or accumulating frame deltas. */
    public void placeBindSubtree(String root, Matrix4f transform) {
        int index = boneIndex(root);
        if (index < 0) return;
        placeBindSubtree(index, transform);
        outputGeneration++;
    }

    private void placeBindSubtree(int index, Matrix4f transform) {
        RuntimeBoneRenderStatus status = indexedStatuses[index];
        Matrix4f bind = indexedBindGlobals[index];
        if (status != null && bind != null) {
            Matrix4f global = transform.mul(bind, status.global());
            status.update(global, bind, status.visible());
            indexedGlobals[index] = global;
        }
        for (int child : indexedChildren[index]) placeBindSubtree(child, transform);
    }

    private boolean markBaseTimeDirty(float nextTime) {
        if (baseClipAccess == null
                || sameFloat(baseClipAccess.effectiveTime(baseTime, true),
                baseClipAccess.effectiveTime(nextTime, true))) {
            return false;
        }
        boolean dirty = false;
        for (int i = 0; i < indexedBoneNames.length; i++) {
            if (indexedNodes[i] != null && baseClipAccess.timeVarying(i)) {
                localDirtyScratch[i] = true;
                dirty = true;
            }
        }
        return dirty;
    }

    private void compileDirtyBranches() {
        for (int i = 0; i < localDirtyScratch.length; i++) {
            if (!localDirtyScratch[i]) continue;
            for (int current = i; current >= 0 && !branchDirtyScratch[current];
                 current = indexedParents[current]) {
                branchDirtyScratch[current] = true;
            }
        }
    }

    private void bakeRuntimeHierarchy(boolean full) {
        lastLocalEvaluationCount = 0;
        lastGlobalUpdateCount = 0;
        Arrays.fill(visitedIndexedScratch, false);
        for (int root : indexedRoots) {
            bakeRuntimeBone(root, identityParent, false, full);
        }
        if (full) {
            for (int i = 0; i < indexedBoneNames.length; i++) {
                if (!visitedIndexedScratch[i]) {
                    int parent = indexedParents[i];
                    Matrix4f parentGlobal = parent >= 0 && visitedIndexedScratch[parent]
                            ? indexedGlobals[parent] : identityParent;
                    bakeRuntimeBone(i, parentGlobal, false, true);
                }
            }
        }
    }

    private void bakeRuntimeBone(int boneIndex, Matrix4f parentGlobal, boolean parentChanged, boolean full) {
        if (boneIndex < 0 || boneIndex >= indexedBoneNames.length || visitedIndexedScratch[boneIndex]) return;
        visitedIndexedScratch[boneIndex] = true;
        if (!full && !parentChanged && !branchDirtyScratch[boneIndex]) return;
        String boneName = indexedBoneNames[boneIndex];
        boolean localChanged = full || localDirtyScratch[boneIndex] || indexedLocals[boneIndex] == null;
        Matrix4f local = indexedLocals[boneIndex];
        if (localChanged) {
            if (local == null) {
                local = new Matrix4f();
                indexedLocals[boneIndex] = local;
            }
            var info = indexedNodes[boneIndex];
            if (info == null) {
                local.set(bindLocalFromRuntime(boneName));
            } else {
                runtimeLocalInto(info, boneName, boneIndex, local);
            }
            lastLocalEvaluationCount++;
        }
        boolean globalChanged = full || parentChanged || localChanged || indexedGlobals[boneIndex] == null;
        if (!globalChanged) {
            for (int child : indexedChildren[boneIndex]) {
                bakeRuntimeBone(child, indexedGlobals[boneIndex], false, false);
            }
            return;
        }
        Matrix4f global = globalForWrite(boneName, boneIndex);
        global.set(parentGlobal).mul(local);
        Matrix4f bind = indexedBindGlobals[boneIndex];
        if (bind == null) {
            bind = bindGlobalSource(boneName);
            putBindGlobal(boneName, boneIndex, bind);
        }
        RuntimeBoneRenderStatus status = statusForWrite(boneName, boneIndex);
        status.update(global, bind, true);
        lastGlobalUpdateCount++;
        for (int child : indexedChildren[boneIndex]) {
            bakeRuntimeBone(child, global, true, full);
        }
    }

    private Matrix4f bindLocalFromRuntime(String boneName) {
        Matrix4f cached = bindLocalSourceCache.get(boneName);
        if (cached != null) return cached;
        Matrix4f resolved;
        if (model.jmeRuntime() != null) {
            Matrix4f bindLocal = model.jmeRuntime().bindLocal(boneName);
            if (bindLocal != null) {
                resolved = bindLocal;
                bindLocalSourceCache.put(boneName, resolved);
                return resolved;
            }
        }
        GltfModelCache.NodeInfo info = model.nodeInfo(boneName);
        resolved = info == null ? new Matrix4f() : new Matrix4f(info.localTransform());
        bindLocalSourceCache.put(boneName, resolved);
        return resolved;
    }

    private Matrix4f globalSource(String boneName) {
        if (runtimeMode) {
            Matrix4f runtime = runtimeGlobal(boneName);
            if (runtime != null) return runtime;
            return bindGlobalSource(boneName);
        }
        if (sourcePose != null && sourcePose.animated() && model.nodeInfo(boneName) != null) {
            return new Matrix4f(sourcePose.global(boneName));
        }
        return bindGlobalSource(boneName);
    }

    private Matrix4f runtimeGlobal(String boneName) {
        if (!runtimeMode || model.nodeInfo(boneName) == null) return null;
        GltfModelCache.NodeInfo info = model.nodeInfo(boneName);
        Matrix4f local = runtimeLocal(info, boneName);
        if (local == null) return null;
        if (info.parent() == null || info.parent().isBlank()) return local;
        Matrix4f parent = globalRef(info.parent());
        if (parent == null) parent = globalSource(info.parent());
        return new Matrix4f(parent).mul(local);
    }

    private Matrix4f hiddenGlobal(String boneName) {
        GltfModelCache.NodeInfo info = model.nodeInfo(boneName);
        if (info == null) return global(boneName);
        Matrix4f local = hiddenLocal(info, boneName);
        if (info.parent() == null || info.parent().isBlank()) {
            return local;
        }
        return new Matrix4f(global(info.parent())).mul(local);
    }

    private Matrix4f hiddenLocal(GltfModelCache.NodeInfo info, String boneName) {
        Matrix4f local = runtimeMode ? runtimeLocal(info, boneName) : new Matrix4f(info.localTransform());
        Vector3f position = local.getTranslation(new Vector3f());
        Quaternionf rotation = local.getUnnormalizedRotation(new Quaternionf()).normalize();
        return new Matrix4f().translation(position).rotate(rotation).scale(0.0F);
    }

    private Matrix4f runtimeLocal(GltfModelCache.NodeInfo info, String boneName) {
        return runtimeLocalInto(info, boneName, boneIndex(boneName), new Matrix4f());
    }

    private MutableLocalPose bindPose(GltfModelCache.NodeInfo info, int boneIndex) {
        if (boneIndex >= 0 && indexedBindPoses[boneIndex] != null) return indexedBindPoses[boneIndex];
        MutableLocalPose pose = new MutableLocalPose();
        pose.setBase(info);
        if (boneIndex >= 0) indexedBindPoses[boneIndex] = pose;
        return pose;
    }

    private Matrix4f runtimeLocalInto(GltfModelCache.NodeInfo info, String boneName, int boneIndex,
                                      Matrix4f target) {
        MutableLocalPose bindReferencePose = bindPose(info, boneIndex);
        sampleClipAccessInto(baseClipAccess, baseTime, bindReferencePose, boneIndex, mixedPose, true);
        baseReferencePose.copyFrom(mixedPose);
        float authoredActionWeight = 0.0F;
        for (int layerIndex = 0; layerIndex < compiledRuntimeLayers.size(); layerIndex++) {
            CompiledLayer compiledLayer = compiledRuntimeLayers.get(layerIndex);
            if (!compiledLayer.affects(boneName, boneIndex)) {
                if (compiledLayer.follows(boneName, boneIndex)) {
                    applyFollowedBoneDelta(compiledLayer, layerIndex);
                }
                continue;
            }
            sampleRuntimeLayerInto(compiledLayer, bindReferencePose, boneName, boneIndex, overlayPose);
            if ("action".equals(compiledLayer.layer.graphLayer())
                    && !AmmoPoseLayerOwnership.preservesAmmoDuringAction(
                            compiledLayer.layer.stateName(), compiledLayer.layer.channel())
                    && compiledLayer.clipAccess != null && compiledLayer.clipAccess.hasBone(boneIndex)) {
                authoredActionWeight = Math.max(authoredActionWeight, compiledLayer.weight);
            }
            if (compiledLayer.clipStartReference != null) {
                clipStartReferencePose.copyFrom(bindReferencePose);
                StaticLocalTransform reference = compiledLayer.clipStartReference.transform(boneName, boneIndex);
                if (reference != null) clipStartReferencePose.apply(reference);
                // Count-dependent belt deformation is relative to its own full-belt frame,
                // never an absolute replacement of the authored idle/fire orientation.
                // Reloads temporarily own only bones for which they have tracks.
                float weight = compiledLayer.weight * ("ammo_state".equals(compiledLayer.layer.graphLayer())
                        ? 1.0F - Math.clamp(authoredActionWeight, 0.0F, 1.0F) : 1.0F);
                mixedPose.additiveFrom(clipStartReferencePose, overlayPose, weight);
                continue;
            }
            applyRuntimeLayerBlend(mixedPose, baseReferencePose, bindReferencePose,
                    overlayPose, compiledLayer);
        }
        mixedPose.matrixInto(target);
        return target;
    }

    /**
     * Copies only one layer's authored local-space delta to a sibling target bone. This keeps
     * the target's current base/action pose intact while allowing a weapon-only ADS correction
     * to carry an independent arm root with it.
     */
    private void applyFollowedBoneDelta(CompiledLayer compiled, int layerIndex) {
        RuntimePoseGraph.LayerNode layer = compiled.layer;
        if (layer == null || compiled.followSourceBone == null || compiled.followSourceBone.isBlank()) {
            return;
        }
        String sourceBone = compiled.followSourceBone;
        int sourceIndex = compiled.followSourceBoneIndex;
        GltfModelCache.NodeInfo sourceInfo = sourceIndex < 0 ? model.nodeInfo(sourceBone) : indexedNodes[sourceIndex];
        if (sourceInfo == null) return;

        MutableLocalPose followBindPose = bindPose(sourceInfo, sourceIndex);
        sampleClipAccessInto(baseClipAccess, baseTime, followBindPose, compiled.followSourceBoneIndex,
                followBasePose, true);

        // Rebuild the source pose exactly as it existed immediately before this layer. ADS can
        // contain more than one follower (aim_additive followed by aim_fire). Measuring every
        // follower from the base clip makes the later recoil layer include the aim correction a
        // second time, so the independently rendered arms drift even though hip fire is rigid.
        followResultPose.copyFrom(followBasePose);
        if (!usesStableBaseFollowReference(compiled)) {
            int priorLayerCount = Math.min(layerIndex, compiledRuntimeLayers.size());
            for (int i = 0; i < priorLayerCount; i++) {
                CompiledLayer prior = compiledRuntimeLayers.get(i);
                if (!prior.affects(sourceBone, compiled.followSourceBoneIndex)) continue;
                sampleRuntimeLayerInto(prior, followBindPose, sourceBone,
                        compiled.followSourceBoneIndex, followOverlayPose);
                applyRuntimeLayerBlend(followResultPose, followBasePose, followBindPose,
                        followOverlayPose, prior);
            }
        }

        followResultPose.matrixInto(followBeforeMatrix);
        sampleRuntimeLayerInto(compiled, followBindPose, sourceBone,
                compiled.followSourceBoneIndex, followOverlayPose);
        applyRuntimeLayerBlend(followResultPose, followBasePose, followBindPose,
                followOverlayPose, compiled);
        followResultPose.matrixInto(followAfterMatrix);
        followInverseMatrix.set(followBeforeMatrix).invert();
        mixedPose.matrixInto(followCurrentTargetMatrix);
        followTargetMatrix.set(followAfterMatrix)
                .mul(followInverseMatrix)
                .mul(followCurrentTargetMatrix);
        mixedPose.setFromMatrix(followTargetMatrix);
    }

    private static boolean usesStableBaseFollowReference(CompiledLayer compiled) {
        // The persistent ADS grip is authored as one correction from the ordinary grip. Measuring
        // that correction after a temporary full-pose action conjugates it by the action's current
        // tag_weapon transform. When the action releases, the same ADS clip then produces a
        // slightly different arms_root matrix even if the action's first/last arm frames match.
        // Recoil and other action-relative followers deliberately keep the previous-layer reference.
        return compiled != null && compiled.layer != null
                && "aim_grip".equals(compiled.layer.graphLayer());
    }

    private void sampleRuntimeLayerInto(CompiledLayer compiled, MutableLocalPose bindPose,
                                        String boneName, int boneIndex, MutableLocalPose target) {
        RuntimePoseGraph.LayerNode layer = compiled.layer;
        if (!sampleStaticLayerInto(compiled, bindPose, boneName, boneIndex, target)) {
            sampleClipAccessInto(compiled.clipAccess, compiled.sampleTime(boneName),
                    bindPose, boneIndex, target,
                    layer.channel() == null || layer.channel().loop());
            samplePairedLayerInto(compiled, bindPose, boneIndex, target);
        }
    }

    private static void applyRuntimeLayerBlend(MutableLocalPose result,
                                               MutableLocalPose baseReference,
                                               MutableLocalPose bindReference,
                                               MutableLocalPose overlay,
                                               CompiledLayer compiled) {
        switch (compiled.referenceSpace) {
            case DELTA_ADDITIVE -> result.deltaAdditiveFrom(overlay, compiled.weight);
            case BIND_ADDITIVE -> result.additiveFrom(bindReference, overlay, compiled.weight);
            case BASE_ADDITIVE -> result.additiveFrom(baseReference, overlay, compiled.weight);
            case CLIP_START_ADDITIVE -> throw new IllegalStateException("Clip-start layer requires its cached reference");
            case OVERRIDE -> result.blendFrom(overlay, compiled.weight);
        }
    }

    private void samplePairedLayerInto(CompiledLayer compiled, MutableLocalPose bindPose,
                                       int boneIndex, MutableLocalPose target) {
        RuntimePoseGraph.LayerNode layer = compiled.layer;
        if (layer == null || layer.pairedClipName() == null || layer.pairedClipName().isBlank()
                || compiled.pairedWeight <= 0.0F) {
            return;
        }
        sampleClipAccessInto(compiled.pairedClipAccess, compiled.pairedTimeSeconds,
                bindPose, boneIndex, pairedOverlayPose,
                layer.channel() == null || layer.channel().loop());
        target.blendFrom(pairedOverlayPose, Math.clamp(compiled.pairedWeight, 0.0F, 1.0F));
    }

    private boolean sampleStaticLayerInto(CompiledLayer compiled, MutableLocalPose bindPose,
                                          String boneName, int boneIndex, MutableLocalPose target) {
        RuntimePoseGraph.LayerNode layer = compiled.layer;
        if (!isStaticLayer(layer)) {
            return false;
        }
        IndexedClipChannels clipAccess = compiled.clipAccess;
        if (clipAccess == null || !clipAccess.hasBone(boneIndex)) {
            return false;
        }
        float sampleTime = compiled.sampleTime(boneName);
        StaticLayerKey key = new StaticLayerKey(System.identityHashCode(animationSet), layer.clipName(),
                Math.round(sampleTime * 100000.0F),
                layer.channel() == null || layer.channel().loop(), indexedBoneNames.length);
        Map<StaticLayerKey, StaticClipPose> byLayer = STATIC_LAYER_CACHE.computeIfAbsent(model,
                ignored -> new HashMap<>());
        StaticClipPose staticPose = byLayer.computeIfAbsent(key,
                ignored -> new StaticClipPose(clipAccess, sampleTime, key.loopOverride()));
        StaticLocalTransform transform = staticPose.transform(boneName, boneIndex);
        if (transform == null) {
            return false;
        }
        target.copyFrom(bindPose);
        target.apply(transform);
        return true;
    }

    static boolean isStaticLayer(RuntimePoseGraph.LayerNode layer) {
        if (layer == null || layer.channel() == null) {
            return false;
        }
        String graphLayer = layer.graphLayer();
        String stateName = layer.stateName();
        return "aim_grip".equals(graphLayer)
                || "canted_optic_handoff".equals(graphLayer)
                || "empty_state".equals(graphLayer)
                || "ammo_state".equals(graphLayer)
                || "fire_mode_state".equals(graphLayer)
                || GunAnimationHandler.EMPTY_ADDITIVE.equals(stateName)
                || GunAnimationHandler.BULLET_ADDITIVE.equals(stateName)
                || GunAnimationHandler.FIREMODE_SEMI_STATIC.equals(stateName)
                || GunAnimationHandler.FIREMODE_BURST_STATIC.equals(stateName)
                || GunAnimationHandler.FIREMODE_AUTO_STATIC.equals(stateName)
                || GunAnimationHandler.FIREMODE_CHARGE_STATIC.equals(stateName)
                || "ads_up_additive".equals(stateName);
    }

    private static boolean sameFloat(float first, float second) {
        return Float.floatToIntBits(first) == Float.floatToIntBits(second);
    }

    private RuntimePoseGraph.Graph computePoseGraph() {
        if (animationSnapshot != null && animationSnapshot.poseGraph() != null) {
            return animationSnapshot.poseGraph();
        }
        RuntimeBaseSample base = baseSample;
        if (base == null) {
            base = new RuntimeBaseSample("idle",
                    com.sgr792.gwo.client.animation.GunAnimationStateMachine.worldSeconds());
        }
        return RuntimePoseGraph.resolve(definition, animationSet, base);
    }

    private void sampleClipAccessInto(IndexedClipChannels clipAccess, float timeSeconds,
                                      MutableLocalPose bindPose, int boneIndex,
                                      MutableLocalPose target, boolean loopOverride) {
        target.copyFrom(bindPose);
        if (clipAccess == null || !clipAccess.hasBone(boneIndex)) return;
        clipAccess.sampleInto(boneIndex, timeSeconds, transformScratch, loopOverride);
        target.apply(transformScratch);
    }

    private GunAnimationCache.Clip clip(String clipName) {
        return clipCache.computeIfAbsent(clipName, name -> animationSet.clip(definition.animationClip(name)));
    }

    private GunAnimationCache.Clip exactClip(String clipName) {
        return exactClipCache.computeIfAbsent(clipName,
                name -> animationSet.exactClip(definition.animationClip(name)));
    }

    private IndexedClipChannels clipAccess(GunAnimationCache.Clip clip) {
        if (clip == null) return null;
        if (clip.nativeOnly()) throw new IllegalStateException("Protected clip requires native pose graph routing");
        return clipAccessCache.computeIfAbsent(clip, ignored ->
                IndexedClipChannels.compile(clip, indexedBoneNames));
    }

    private List<CompiledLayer> compileRuntimeLayers(List<RuntimePoseGraph.LayerNode> layers) {
        if (layers == null || layers.isEmpty()) return List.of();
        List<CompiledLayer> compiled = new ArrayList<>(layers.size());
        for (RuntimePoseGraph.LayerNode layer : layers) {
            CompiledLayer next = CompiledLayer.compile(layer, indexedBoneNames, model, layer.resolvedClip() != null ? layer.resolvedClip() : exactClip(layer.clipName()),
                    layer.resolvedPairedClip() != null ? layer.resolvedPairedClip() : exactClip(layer.pairedClipName()));
            GunAnimationCache.Clip resolvedClip = layer.resolvedClip();
            next.clipAccess = clipAccess(resolvedClip != null ? resolvedClip : exactClip(layer.clipName()));
            if (next.referenceSpace == PoseReferenceSpace.CLIP_START_ADDITIVE) {
                StaticLayerKey key = new StaticLayerKey(System.identityHashCode(animationSet),
                        layer.clipName(), 0, false, indexedBoneNames.length);
                next.clipStartReference = STATIC_LAYER_CACHE.computeIfAbsent(model, ignored -> new HashMap<>())
                        .computeIfAbsent(key, ignored -> new StaticClipPose(next.clipAccess, 0.0F, false));
            }
            next.pairedClipAccess = layer.pairedClipName() == null || layer.pairedClipName().isBlank()
                    ? null : clipAccess(layer.resolvedPairedClip() != null
                    ? layer.resolvedPairedClip() : exactClip(layer.pairedClipName()));
            compiled.add(next);
        }
        return List.copyOf(compiled);
    }

    private void initializeBoneIndex() {
        if (model == null) return;
        for (String nodeName : model.nodeNames()) {
            addBoneIndex(nodeName);
        }
        if (model.jmeRuntime() != null) {
            for (var bone : model.jmeRuntime().bones()) {
                addBoneIndex(bone.name());
            }
        }
        int size = boneIndices.size();
        indexedNodes = new GltfModelCache.NodeInfo[size];
        indexedBindPoses = new MutableLocalPose[size];
        indexedLocals = new Matrix4f[size];
        indexedGlobals = new Matrix4f[size];
        indexedBindGlobals = new Matrix4f[size];
        indexedStatuses = new RuntimeBoneRenderStatus[size];
        indexedParents = new int[size];
        Arrays.fill(indexedParents, -1);
        indexedChildren = new int[size][];
        localDirtyScratch = new boolean[size];
        branchDirtyScratch = new boolean[size];
        visitedIndexedScratch = new boolean[size];
        indexedBoneNames = new String[size];
        for (Map.Entry<String, Integer> entry : boneIndices.entrySet()) {
            int index = entry.getValue();
            if (index >= 0 && index < indexedBoneNames.length) {
                indexedBoneNames[index] = entry.getKey();
            }
        }
        flattenedPose = new FlattenedBonePose(indexedBoneNames, indexedGlobals, indexedBindGlobals, indexedStatuses);
        initializeIndexedHierarchy();
    }

    private void addBoneIndex(String boneName) {
        if (boneName == null || boneName.isBlank() || boneIndices.containsKey(boneName)) return;
        boneIndices.put(boneName, boneIndices.size());
    }

    public int boneIndex(String boneName) {
        if (boneName == null || boneName.isBlank()) return -1;
        return boneIndices.getOrDefault(boneName, -1);
    }

    private Matrix4f globalRef(String boneName) {
        int index = boneIndex(boneName);
        if (index >= 0) {
            return indexedGlobals[index];
        }
        return globals.get(boneName);
    }

    private Matrix4f bindGlobalRef(String boneName) {
        int index = boneIndex(boneName);
        if (index >= 0) {
            return indexedBindGlobals[index];
        }
        return bindGlobals.get(boneName);
    }

    private Matrix4f globalForWrite(String boneName, int index) {
        if (index >= 0) {
            Matrix4f global = indexedGlobals[index];
            if (global == null) {
                global = new Matrix4f();
                indexedGlobals[index] = global;
            }
            return global;
        }
        return globals.computeIfAbsent(boneName, ignored -> new Matrix4f());
    }

    private void putGlobal(String boneName, Matrix4f global) {
        int index = boneIndex(boneName);
        if (index >= 0) {
            indexedGlobals[index] = global;
        } else {
            globals.put(boneName, global);
        }
    }

    private void putBindGlobal(String boneName, Matrix4f bind) {
        int index = boneIndex(boneName);
        putBindGlobal(boneName, index, bind);
    }

    private void putBindGlobal(String boneName, int index, Matrix4f bind) {
        if (index >= 0) {
            indexedBindGlobals[index] = bind;
        } else {
            bindGlobals.put(boneName, bind);
        }
    }

    private RuntimeBoneRenderStatus statusForWrite(String boneName) {
        int index = boneIndex(boneName);
        return statusForWrite(boneName, index);
    }

    private RuntimeBoneRenderStatus statusForWrite(String boneName, int index) {
        if (index >= 0) {
            RuntimeBoneRenderStatus status = indexedStatuses[index];
            if (status == null) {
                status = new RuntimeBoneRenderStatus(boneName);
                indexedStatuses[index] = status;
            }
            return status;
        }
        return statuses.computeIfAbsent(boneName, RuntimeBoneRenderStatus::new);
    }

    private void initializeIndexedHierarchy() {
        @SuppressWarnings("unchecked")
        List<Integer>[] children = new List[indexedBoneNames.length];
        List<Integer> roots = new ArrayList<>();
        for (int i = 0; i < indexedBoneNames.length; i++) {
            children[i] = new ArrayList<>();
        }
        Map<String, String> runtimeParents = new HashMap<>();
        if (model.jmeRuntime() != null) {
            for (var bone : model.jmeRuntime().bones()) {
                runtimeParents.putIfAbsent(bone.name(), bone.parentName());
            }
        }
        for (int i = 0; i < indexedBoneNames.length; i++) {
            String boneName = indexedBoneNames[i];
            GltfModelCache.NodeInfo info = model.nodeInfo(boneName);
            indexedNodes[i] = info;
            String parentName = info == null ? runtimeParents.get(boneName) : info.parent();
            int parent = boneIndex(parentName);
            if (parent == i) parent = -1;
            indexedParents[i] = parent;
            if (parent >= 0) {
                children[parent].add(i);
            } else {
                roots.add(i);
            }
        }
        for (int i = 0; i < children.length; i++) {
            indexedChildren[i] = children[i].stream().mapToInt(Integer::intValue).toArray();
        }
        indexedRoots = roots.stream().mapToInt(Integer::intValue).toArray();
    }

    private Matrix4f bindGlobalSource(String boneName) {
        return bindGlobalSourceCache.computeIfAbsent(boneName, this::computeBindGlobalSource);
    }

    private Matrix4f computeBindGlobalSource(String boneName) {
        GltfModelCache.NodeInfo info = model.nodeInfo(boneName);
        if (info != null) return new Matrix4f(info.globalTransform());
        if (model.jmeRuntime() != null) {
            Matrix4f bind = model.jmeRuntime().bindGlobal(boneName);
            if (bind != null) return bind;
        }
        if (!runtimeMode && sourcePose != null && model.nodeInfo(boneName) != null) {
            return new Matrix4f(sourcePose.bindGlobal(boneName));
        }
        return new Matrix4f();
    }

    private static final class MutableLocalPose {
        private final Vector3f position = new Vector3f();
        private final Quaternionf rotation = new Quaternionf();
        private final Vector3f scale = new Vector3f();

        private void setBase(GltfModelCache.NodeInfo info) {
            info.localTransform().getTranslation(position);
            info.localTransform().getUnnormalizedRotation(rotation).normalize();
            info.localTransform().getScale(scale);
        }

        private void copyFrom(MutableLocalPose source) {
            position.set(source.position);
            rotation.set(source.rotation);
            scale.set(source.scale);
        }

        private void apply(GunAnimationCache.MutableBoneTransform transform) {
            if (transform.positionAnimated) {
                position.set(transform.position[0], transform.position[1], transform.position[2]);
            }
            if (transform.rotationAnimated) {
                float[] values = transform.rotation;
                if (values.length >= 4) {
                    rotation.set(values[0], values[1], values[2], values[3]).normalize();
                } else {
                    rotation.rotationXYZ(
                            (float) Math.toRadians(values[0]),
                            (float) Math.toRadians(values[1]),
                            (float) Math.toRadians(values[2]));
                }
            }
            if (transform.scaleAnimated) {
                scale.set(transform.scale[0], transform.scale[1], transform.scale[2]);
            }
        }

        private void apply(StaticLocalTransform transform) {
            if (transform.positionAnimated()) {
                float[] values = transform.position();
                position.set(values[0], values[1], values[2]);
            }
            if (transform.rotationAnimated()) {
                float[] values = transform.rotation();
                if (values.length >= 4) {
                    rotation.set(values[0], values[1], values[2], values[3]).normalize();
                } else {
                    rotation.rotationXYZ(
                            (float) Math.toRadians(values[0]),
                            (float) Math.toRadians(values[1]),
                            (float) Math.toRadians(values[2]));
                }
            }
            if (transform.scaleAnimated()) {
                float[] values = transform.scale();
                scale.set(values[0], values[1], values[2]);
            }
        }

        private void blendFrom(MutableLocalPose overlay, float weight) {
            if (weight <= 0.0F) return;
            if (weight >= 1.0F) {
                position.set(overlay.position);
                rotation.set(overlay.rotation);
                scale.set(overlay.scale);
                return;
            }
            position.lerp(overlay.position, weight);
            rotation.slerp(overlay.rotation, weight);
            scale.lerp(overlay.scale, weight);
        }

        private void additiveFrom(MutableLocalPose bind, MutableLocalPose overlay, float weight) {
            if (weight <= 0.0F) return;
            position.set(
                    RuntimeAdditiveMath.component(position.x, bind.position.x, overlay.position.x, weight),
                    RuntimeAdditiveMath.component(position.y, bind.position.y, overlay.position.y, weight),
                    RuntimeAdditiveMath.component(position.z, bind.position.z, overlay.position.z, weight));
            Quaternionf delta = new Quaternionf(bind.rotation).invert().mul(overlay.rotation).normalize();
            if (weight < 1.0F) {
                delta = new Quaternionf().slerp(delta, weight).normalize();
            }
            rotation.mul(delta).normalize();
            scale.x *= lerp(1.0F, safeRatio(overlay.scale.x, bind.scale.x), weight);
            scale.y *= lerp(1.0F, safeRatio(overlay.scale.y, bind.scale.y), weight);
            scale.z *= lerp(1.0F, safeRatio(overlay.scale.z, bind.scale.z), weight);
        }

        private void setFromMatrix(Matrix4f matrix) {
            matrix.getTranslation(position);
            matrix.getUnnormalizedRotation(rotation).normalize();
            matrix.getScale(scale);
        }

        /** Applies an authored delta directly because the clip already excludes the base pose. */
        private void deltaAdditiveFrom(MutableLocalPose deltaPose, float weight) {
            if (weight <= 0.0F) return;
            position.x += deltaPose.position.x * weight;
            position.y += deltaPose.position.y * weight;
            position.z += deltaPose.position.z * weight;
            Quaternionf delta = weight >= 1.0F
                    ? new Quaternionf(deltaPose.rotation)
                    : new Quaternionf().slerp(deltaPose.rotation, weight);
            rotation.mul(delta.normalize()).normalize();
        }

        private static float safeRatio(float value, float base) {
            return Math.abs(base) <= 1.0E-6F ? 1.0F : value / base;
        }

        private static float lerp(float a, float b, float amount) {
            return a + (b - a) * amount;
        }

        private Matrix4f matrixInto(Matrix4f target) {
            return target.identity().translation(position).rotate(rotation).scale(scale);
        }
    }

    private record StaticLayerKey(int animationSetId, String clipName, int timeKey,
                                  boolean loopOverride, int boneCount) {}

    private static final class CompiledLayer {
        private final RuntimePoseGraph.LayerNode layer;
        private final PoseReferenceSpace referenceSpace;
        private final boolean[] affectedBones;
        private final boolean[] followedBones;
        private final String followSourceBone;
        private final int followSourceBoneIndex;
        private final GltfModelCache.BakedGltfModel model;
        private final java.util.Set<String> replacementPoseBones = new java.util.HashSet<>();
        private IndexedClipChannels clipAccess;
        private StaticClipPose clipStartReference;
        private IndexedClipChannels pairedClipAccess;
        private float timeSeconds;
        private float weight;
        private float pairedTimeSeconds;
        private float pairedWeight;

        private CompiledLayer(RuntimePoseGraph.LayerNode layer, boolean[] affectedBones,
                              boolean[] followedBones, String followSourceBone,
                              int followSourceBoneIndex, GltfModelCache.BakedGltfModel model) {
            this.layer = layer;
            this.referenceSpace = PoseReferenceSpace.require(layer.blend(), "runtime pose layer " + layer.graphLayer());
            this.affectedBones = affectedBones;
            this.followedBones = followedBones;
            this.followSourceBone = followSourceBone;
            this.followSourceBoneIndex = followSourceBoneIndex;
            this.model = model;
            if ("ammo_state".equals(layer.graphLayer()) && !layer.magazinePoseRoot().isBlank()) {
                for (String name : model.nodeNames()) {
                    if (isSameOrDescendant(model, name, layer.magazinePoseRoot())) {
                        replacementPoseBones.add(name);
                    }
                }
            }
            update(layer.timeSeconds(), layer.weight(), layer.pairedTimeSeconds(), layer.pairedWeight());
        }

        private float sampleTime(String boneName) {
            return replacementPoseBones.contains(boneName) ? layer.magazinePoseTime() : timeSeconds;
        }

        private static CompiledLayer compile(RuntimePoseGraph.LayerNode layer, String[] indexedBoneNames,
                                             GltfModelCache.BakedGltfModel model, GunAnimationCache.Clip clip, GunAnimationCache.Clip pairedClip) {
            boolean[] affected = new boolean[indexedBoneNames.length];
            boolean[] followed = new boolean[indexedBoneNames.length];
            for (int i = 0; i < indexedBoneNames.length; i++) {
                String name = indexedBoneNames[i];
                affected[i] = name != null && structurallyAffects(layer, name, model);
            }

            GunDefinition.AnimationChannel channel = layer.channel();
            boolean recoil = "recoil".equals(layer.graphLayer());
            String mode = channel == null ? "auto" : channel.recoilArmMode();
            boolean explicit = channel != null && channel.followSourceBone() != null && !channel.followSourceBone().isBlank();
            boolean autoFollow = recoil && "auto".equals(mode) && !explicit
                    && !hasAuthoredArmMotion(clip) && !hasAuthoredArmMotion(pairedClip);
            boolean enabled = recoil ? !"authored".equals(mode) && (explicit || autoFollow || "follow".equals(mode)) : explicit;
            if (!enabled || (!recoil && !supportsDeltaFollow(layer.blend()))) {
                return new CompiledLayer(layer, affected, followed, "", -1, model);
            }

            String source = explicit ? channel.followSourceBone() : "tag_weapon";
            int sourceIndex = indexOfBone(indexedBoneNames, source);
            var sourceInfo = model.nodeInfo(source);
            if (sourceInfo != null && sourceIndex >= 0 && (channel == null || channel.affects(source))) {
                List<String> targets = explicit && !channel.followTargetBones().isEmpty()
                        ? channel.followTargetBones() : List.of("arms_root");
                for (String target : targets) {
                    var targetInfo = model.nodeInfo(target);
                    if (targetInfo == null || target.equals(source)
                            || !java.util.Objects.equals(sourceInfo.parent(), targetInfo.parent())) continue;
                    int targetIndex = indexOfBone(indexedBoneNames, target);
                    if (targetIndex < 0) continue;
                    followed[targetIndex] = true;
                    excludeFollowedSubtree(model, indexedBoneNames, target, affected, autoFollow, clip, pairedClip);
                }
            }
            return new CompiledLayer(layer, affected, followed, source, sourceIndex, model);
        }

        private static int indexOfBone(String[] names, String target) {
            for (int i = 0; i < names.length; i++) {
                if (target.equals(names[i])) return i;
            }
            return -1;
        }

        // The subtree already receives the parent's motion. Preserve independently animated fingers.
        private static void excludeFollowedSubtree(GltfModelCache.BakedGltfModel model, String[] names,
                                                   String target, boolean[] affected, boolean autoFollow,
                                                   GunAnimationCache.Clip clip, GunAnimationCache.Clip pairedClip) {
            for (int i = 0; i < names.length; i++) {
                String name = names[i];
                if (!affected[i] || name == null || !isSameOrDescendant(model, name, target)) continue;
                if (!autoFollow || (!boneMoves(clip, name) && !boneMoves(pairedClip, name))) {
                    affected[i] = false;
                }
            }
        }

        private void update(float timeSeconds, float weight, float pairedTimeSeconds, float pairedWeight) {
            this.timeSeconds = timeSeconds;
            this.weight = weight;
            this.pairedTimeSeconds = pairedTimeSeconds;
            this.pairedWeight = pairedWeight;
        }

        private boolean markDirtyAndUpdate(boolean[] dirtyBones, float nextTimeSeconds, float nextWeight,
                                           float nextPairedTimeSeconds, float nextPairedWeight) {
            boolean timeChanged = !sameEffectiveTime(clipAccess, timeSeconds, nextTimeSeconds);
            boolean weightChanged = !sameFloat(weight, nextWeight);
            boolean pairedTimeChanged = !sameEffectiveTime(pairedClipAccess,
                    pairedTimeSeconds, nextPairedTimeSeconds);
            boolean pairedWeightChanged = !sameFloat(pairedWeight, nextPairedWeight);
            if (!timeChanged && !weightChanged && !pairedTimeChanged && !pairedWeightChanged) {
                update(nextTimeSeconds, nextWeight, nextPairedTimeSeconds, nextPairedWeight);
                return false;
            }

            boolean dirty = false;
            boolean primaryVisible = weight > 0.0F || nextWeight > 0.0F;
            boolean pairedVisible = pairedWeight > 0.0F || nextPairedWeight > 0.0F;
            if (weightChanged) {
                dirty |= markOwnedBones(dirtyBones, clipAccess, false);
                dirty |= markOwnedBones(dirtyBones, pairedClipAccess, false);
            } else if (primaryVisible && timeChanged) {
                dirty |= markOwnedBones(dirtyBones, clipAccess, true);
            }
            if (primaryVisible && pairedWeightChanged) {
                dirty |= markOwnedBones(dirtyBones, clipAccess, false);
                dirty |= markOwnedBones(dirtyBones, pairedClipAccess, false);
            } else if (primaryVisible && pairedVisible && pairedTimeChanged) {
                dirty |= markOwnedBones(dirtyBones, pairedClipAccess, true);
            }
            if (weightChanged || primaryVisible && timeChanged
                    || primaryVisible && (pairedWeightChanged || pairedVisible && pairedTimeChanged)) {
                dirty |= markFollowedBones(dirtyBones);
            }
            update(nextTimeSeconds, nextWeight, nextPairedTimeSeconds, nextPairedWeight);
            return dirty;
        }

        private boolean markFollowedBones(boolean[] dirtyBones) {
            if (dirtyBones == null || followedBones == null) return false;
            boolean dirty = false;
            int limit = Math.min(dirtyBones.length, followedBones.length);
            for (int i = 0; i < limit; i++) {
                if (!followedBones[i]) continue;
                dirtyBones[i] = true;
                dirty = true;
            }
            return dirty;
        }

        private boolean markOwnedBones(boolean[] dirtyBones, IndexedClipChannels access, boolean varyingOnly) {
            if (access == null || dirtyBones == null) return false;
            boolean dirty = false;
            int limit = Math.min(dirtyBones.length, affectedBones.length);
            for (int i = 0; i < limit; i++) {
                if (!affectedBones[i] || !access.hasBone(i) || varyingOnly && !access.timeVarying(i)) continue;
                dirtyBones[i] = true;
                dirty = true;
            }
            return dirty;
        }

        private boolean sameEffectiveTime(IndexedClipChannels access, float first, float second) {
            if (access == null) return true;
            boolean loop = layer == null || layer.channel() == null || layer.channel().loop();
            return sameFloat(access.effectiveTime(first, loop), access.effectiveTime(second, loop));
        }

        private boolean affects(String boneName, int boneIndex) {
            if (layer == null || weight <= 0.0F) return false;
            boolean primaryOwnsBone = clipAccess != null && clipAccess.hasBone(boneIndex);
            boolean pairedOwnsBone = pairedWeight > 0.0F
                    && pairedClipAccess != null && pairedClipAccess.hasBone(boneIndex);
            if (!primaryOwnsBone && !pairedOwnsBone) return false;
            if (boneIndex >= 0 && boneIndex < affectedBones.length) {
                return affectedBones[boneIndex];
            }
            return structurallyAffects(layer, boneName, model);
        }

        private boolean follows(String boneName, int boneIndex) {
            if (layer == null || weight <= 0.0F || followSourceBoneIndex < 0
                    || clipAccess == null || !clipAccess.hasBone(followSourceBoneIndex)
                    || !("recoil".equals(layer.graphLayer()) || supportsDeltaFollow(layer.blend()))) {
                return false;
            }
            return boneIndex >= 0 && boneIndex < followedBones.length && followedBones[boneIndex];
        }

        private static boolean hasAuthoredArmMotion(GunAnimationCache.Clip clip) {
            return boneMoves(clip,"arms_root") || boneMoves(clip,"LEFT_ARM") || boneMoves(clip,"RIGHT_ARM");
        }

        private static boolean boneMoves(GunAnimationCache.Clip clip, String name) {
            var bone = clip == null ? null : clip.bones().get(name);
            return bone != null && (
                    bone.positionAnimated() && trackMoves(bone.position(), false)
                    || bone.rotationAnimated() && trackMoves(bone.rotation(), true)
                    || bone.scaleAnimated() && trackMoves(bone.scale(), false));
        }
        private static boolean trackMoves(GunAnimationCache.Track track, boolean quaternion) {
            return track != null && track.hasAuthoredMotion(quaternion);
        }

        private static boolean supportsDeltaFollow(String blend) {
            return "bind_additive".equalsIgnoreCase(blend)
                    || "delta_additive".equalsIgnoreCase(blend)
                    || "additive".equalsIgnoreCase(blend);
        }

        private static boolean isSameOrDescendant(GltfModelCache.BakedGltfModel model,
                                                  String boneName,
                                                  String ancestorName) {
            String current = boneName;
            int remaining = 256;
            while (current != null && !current.isBlank() && remaining-- > 0) {
                if (ancestorName.equals(current)) return true;
                GltfModelCache.NodeInfo info = model.nodeInfo(current);
                current = info == null ? null : info.parent();
            }
            return false;
        }

        private static boolean structurallyAffects(RuntimePoseGraph.LayerNode layer, String boneName,
                                                   GltfModelCache.BakedGltfModel model) {
            return (layer.graphSettings() == null || layer.graphSettings().affects(boneName))
                    && (layer.channel() == null || layer.channel().affects(boneName))
                    && !AmmoPoseLayerOwnership.actionOwnsChamberRound(model, layer.graphLayer(), boneName);
        }
    }

    private static final class StaticClipPose {
        private final IndexedClipChannels clipAccess;
        private final float timeSeconds;
        private final boolean loopOverride;
        private final StaticLocalTransform[] indexedTransforms;
        private final boolean[] indexedSampled;

        private StaticClipPose(IndexedClipChannels clipAccess, float timeSeconds, boolean loopOverride) {
            this.clipAccess = clipAccess;
            this.timeSeconds = timeSeconds;
            this.loopOverride = loopOverride;
            int boneCount = clipAccess == null ? 0 : clipAccess.boneCount();
            this.indexedTransforms = new StaticLocalTransform[boneCount];
            this.indexedSampled = new boolean[boneCount];
        }

        private StaticLocalTransform transform(String boneName, int boneIndex) {
            if (boneIndex >= 0 && boneIndex < indexedTransforms.length) {
                return indexedTransform(boneIndex);
            }
            return null;
        }

        private StaticLocalTransform indexedTransform(int boneIndex) {
            if (indexedSampled[boneIndex]) {
                return indexedTransforms[boneIndex];
            }
            indexedSampled[boneIndex] = true;
            if (clipAccess == null || !clipAccess.hasBone(boneIndex)) {
                return null;
            }
            indexedTransforms[boneIndex] = sample(boneIndex);
            return indexedTransforms[boneIndex];
        }

        private StaticLocalTransform sample(int boneIndex) {
            GunAnimationCache.MutableBoneTransform mutable = new GunAnimationCache.MutableBoneTransform();

                if (!clipAccess.sampleInto(boneIndex, timeSeconds, mutable, loopOverride)) {
                    return null;
                }

            return new StaticLocalTransform(
                    mutable.position.clone(),
                    mutable.rotation.clone(),
                    mutable.scale.clone(),
                    mutable.positionAnimated,
                    mutable.rotationAnimated,
                    mutable.scaleAnimated);
        }
    }

    private record StaticLocalTransform(float[] position, float[] rotation, float[] scale,
                                        boolean positionAnimated, boolean rotationAnimated,
                                        boolean scaleAnimated) {}
}
