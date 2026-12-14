package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import org.joml.Matrix4f;

public final class CompiledGltfRenderModel {
    public static final CompiledGltfRenderModel EMPTY =
            new CompiledGltfRenderModel(null, BoneIndexTable.EMPTY, Set.of(), Map.of(), false, false);

    private final GltfModelCache.BakedGltfModel model;
    private final BoneIndexTable boneIndex;
    private final int[] rigidPaletteBones;
    private final Set<String> nodeNames;
    private volatile Map<String, Matrix4f> nodeGlobals;
    private final boolean jmeRuntime;
    private final boolean boneMeshModel;
    private final Map<AmmoSlotSettings, AmmoSlotLayout> ammoSlotLayouts = new ConcurrentHashMap<>();

    private CompiledGltfRenderModel(GltfModelCache.BakedGltfModel model,
                                    BoneIndexTable boneIndex,
                                    Set<String> nodeNames,
                                    Map<String, Matrix4f> nodeGlobals,
                                    boolean jmeRuntime,
                                    boolean boneMeshModel) {
        this.model = model;
        this.boneIndex = boneIndex == null ? BoneIndexTable.EMPTY : boneIndex;
        this.rigidPaletteBones = compileRigidPaletteBones(model, this.boneIndex);
        this.nodeNames = nodeNames == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(nodeNames));
        this.nodeGlobals = model != null && model.hasNativePose() ? null : copyMatrices(nodeGlobals);
        this.jmeRuntime = jmeRuntime;
        this.boneMeshModel = boneMeshModel;
    }

    public static CompiledGltfRenderModel of(GltfModelCache.BakedGltfModel model) {
        if (model == null || model.isEmpty()) {
            return EMPTY;
        }
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (String name : model.nodeNames()) {
            if (name != null && !name.isBlank()) {
                names.add(name);
            }
        }
        Map<String, Matrix4f> globals = new LinkedHashMap<>();
        if (!model.hasNativePose()) for (String name : names) {
            GltfModelCache.NodeInfo info = model.nodeInfo(name);
            if (info != null && info.globalTransform() != null) {
                globals.put(name, new Matrix4f(info.globalTransform()));
            }
        }
        return new CompiledGltfRenderModel(model, BoneIndexTable.from(names), names, globals,
                model.jmeRuntime() != null, model.boneMeshModel() != null);
    }

    private static int[] compileRigidPaletteBones(GltfModelCache.BakedGltfModel model, BoneIndexTable bones) {
        // Native drawables can supply their own segment layout. Keep every slot when it isn't known here.
        if (model == null || model.hasNativePose() || model.hasNativeDrawable()
                || model.boneMeshModel() == null || model.boneMeshModel().isEmpty()) {
            return IntStream.range(0, bones.size()).toArray();
        }
        // The weighted draw pass obtains its joint matrices directly from the pose sampler.
        return model.boneMeshModel().renderableSegments().stream()
                .mapToInt(segment -> bones.indexOf(segment.boneName()))
                .filter(index -> index >= 0).distinct().sorted().toArray();
    }

    private static Map<String, Matrix4f> copyMatrices(Map<String, Matrix4f> matrices) {
        if (matrices == null || matrices.isEmpty()) return Map.of();
        Map<String, Matrix4f> copy = new LinkedHashMap<>();
        matrices.forEach((name, matrix) -> {
            if (name != null && !name.isBlank() && matrix != null) {
                copy.put(name, new Matrix4f(matrix));
            }
        });
        return Collections.unmodifiableMap(copy);
    }

    public GltfModelCache.BakedGltfModel model() {
        return model;
    }

    public BoneIndexTable boneIndex() {
        return boneIndex;
    }

    /** Shared read-only indexes used by the first-person rigid draw pass. */
    public int[] rigidPaletteBones() {
        return rigidPaletteBones;
    }

    public Set<String> nodeNames() {
        return nodeNames;
    }

    public boolean hasBone(String boneName) {
        return boneName != null && !boneName.isBlank() && boneIndex.indexOf(boneName) >= 0;
    }

    public boolean hasMarker(String boneName) {
        return nodeGlobal(boneName) != null;
    }

    public Matrix4f nodeGlobal(String boneName) {
        if (boneName == null || boneName.isBlank()) return null;
        if (model != null && model.hasNativePose() && !NativeMarkerResolver.supports(boneName))
            throw new IllegalStateException("Protected marker requires a signed capability: " + boneName);
        Matrix4f matrix = markerGlobals().get(boneName);
        if (matrix != null) return new Matrix4f(matrix);
        if (model == null || model.hasNativePose()) return null;
        var anchor = model.anchor(boneName);
        return anchor == null ? null : new Matrix4f().translation(anchor);
    }

    private Map<String, Matrix4f> markerGlobals() {
        Map<String, Matrix4f> snapshot = nodeGlobals;
        if (snapshot != null) return snapshot;
        synchronized (this) {
            if (nodeGlobals == null) nodeGlobals = copyMatrices(NativeMarkerResolver.bindMarkers(model));
            return nodeGlobals;
        }
    }

    public Matrix4f markerGlobal(String boneName) {
        Matrix4f matrix = nodeGlobal(boneName);
        return matrix == null ? null : JmeBonePoseSampler.correctMarkerMatrix(matrix);
    }

    public Matrix4f markerMatrix(String boneName, boolean markerSpace) {
        return markerSpace ? markerGlobal(boneName) : nodeGlobal(boneName);
    }

    public boolean jmeRuntime() {
        return jmeRuntime;
    }

    public boolean boneMeshModel() {
        return boneMeshModel;
    }

    /** Returns a layout compiled once per model/settings pair. */
    public AmmoSlotLayout ammoSlotLayout(AmmoSlotSettings settings) {
        AmmoSlotSettings resolved = settings == null ? AmmoSlotSettings.DEFAULT : settings;
        return ammoSlotLayouts.computeIfAbsent(resolved, ignored -> AmmoSlotLayout.scan(
                model, resolved, boneIndex::indexOf));
    }

    public boolean empty() {
        return model == null || nodeNames.isEmpty() && !jmeRuntime && !boneMeshModel;
    }
}
