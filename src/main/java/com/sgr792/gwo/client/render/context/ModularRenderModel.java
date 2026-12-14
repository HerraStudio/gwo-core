package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.render.gpu.GltfRenderMaterial;
import com.sgr792.gwo.client.render.gpu.RenderMaterialState;
import com.sgr792.gwo.client.runtime.RuntimeBoneRenderStatus;
import java.util.List;

public final class ModularRenderModel {
    public enum Kind {
        EMPTY,
        GUN,
        MODULE,
        ARMS,
        FX_PREVIEW
    }

    public static final ModularRenderModel EMPTY = new ModularRenderModel(Kind.EMPTY, null, CompiledGltfRenderModel.EMPTY,
            null, GunVisualState.EMPTY, ModuleVisualState.EMPTY, GunSlotVisibilityState.EMPTY);

    private final Kind kind;
    private final GltfModelCache.BakedGltfModel model;
    private final CompiledGltfRenderModel compiledModel;
    private final BoneIndexTable boneIndex;
    private final RenderMarkerIndex markerIndex;
    private final RuntimeBoneRenderStatus[] boneStatuses;
    private final List<GltfModelCache.NodeMesh> meshBuffers;
    private final GltfRenderMaterial material;
    private final RenderMaterialState materialState;
    private final List<GltfRenderMaterial> materials;
    private final GunVisualState gunVisualState;
    private final ModuleVisualState moduleVisualState;
    private final GunSlotVisibilityState visibilityState;

    private ModularRenderModel(Kind kind,
                               GltfModelCache.BakedGltfModel model,
                               CompiledGltfRenderModel compiledModel,
                               GltfRenderMaterial material,
                               GunVisualState gunVisualState,
                               ModuleVisualState moduleVisualState,
                               GunSlotVisibilityState visibilityState) {
        this.kind = kind == null ? Kind.EMPTY : kind;
        this.model = model;
        this.compiledModel = compiledModel == null ? CompiledGltfRenderModel.EMPTY : compiledModel;
        this.boneIndex = this.compiledModel.boneIndex();
        this.markerIndex = RenderMarkerIndex.from(this.boneIndex);
        this.boneStatuses = createBoneStatuses(this.boneIndex);
        this.meshBuffers = model == null ? List.of() : List.copyOf(model.nodeMeshes());
        this.material = material;
        this.materialState = RenderMaterialState.of(material);
        this.materials = material == null ? List.of() : List.of(material);
        this.gunVisualState = gunVisualState == null ? GunVisualState.EMPTY : gunVisualState;
        this.moduleVisualState = moduleVisualState == null ? ModuleVisualState.EMPTY : moduleVisualState;
        this.visibilityState = visibilityState == null ? GunSlotVisibilityState.EMPTY : visibilityState;
    }

    public static ModularRenderModel of(GltfModelCache.BakedGltfModel model, GltfRenderMaterial material) {
        return ofGun(model, material, GunVisualState.EMPTY, GunSlotVisibilityState.EMPTY);
    }

    public static ModularRenderModel ofGun(GltfModelCache.BakedGltfModel model,
                                           GltfRenderMaterial material,
                                           GunVisualState visualState,
                                           GunSlotVisibilityState visibilityState) {
        if (model == null) return EMPTY;
        return new ModularRenderModel(Kind.GUN, model, CompiledGltfRenderModel.of(model), material,
                visualState, ModuleVisualState.EMPTY, visibilityState);
    }

    public static ModularRenderModel ofModule(GltfModelCache.BakedGltfModel model,
                                              GltfRenderMaterial material,
                                              ModuleVisualState visualState) {
        if (model == null) return EMPTY;
        return new ModularRenderModel(Kind.MODULE, model, CompiledGltfRenderModel.of(model), material,
                GunVisualState.EMPTY, visualState, GunSlotVisibilityState.EMPTY);
    }

    public static ModularRenderModel ofArms(GltfModelCache.BakedGltfModel model,
                                            GltfRenderMaterial material) {
        if (model == null) return EMPTY;
        return new ModularRenderModel(Kind.ARMS, model, CompiledGltfRenderModel.of(model), material,
                GunVisualState.EMPTY, ModuleVisualState.EMPTY, GunSlotVisibilityState.EMPTY);
    }

    public static ModularRenderModel ofFxPreview(GltfModelCache.BakedGltfModel model,
                                                 GltfRenderMaterial material) {
        if (model == null) return EMPTY;
        return new ModularRenderModel(Kind.FX_PREVIEW, model, CompiledGltfRenderModel.of(model), material,
                GunVisualState.EMPTY, ModuleVisualState.EMPTY, GunSlotVisibilityState.EMPTY);
    }

    public Kind kind() {
        return kind;
    }

    public boolean empty() {
        return compiledModel.empty();
    }

    public GltfModelCache.BakedGltfModel model() {
        return model;
    }

    public CompiledGltfRenderModel compiledModel() {
        return compiledModel;
    }

    public BoneIndexTable boneIndex() {
        return boneIndex;
    }

    public RenderMarkerIndex markerIndex() {
        return markerIndex;
    }

    public RuntimeBoneRenderStatus[] boneStatuses() {
        return boneStatuses;
    }

    public RuntimeBoneRenderStatus boneStatus(int index) {
        return index >= 0 && index < boneStatuses.length ? boneStatuses[index] : null;
    }

    public RuntimeBoneRenderStatus boneStatus(String boneName) {
        return boneStatus(boneIndex.indexOf(boneName));
    }

    public int boneStatusCount() {
        return boneStatuses.length;
    }

    public List<GltfModelCache.NodeMesh> meshBuffers() {
        return meshBuffers;
    }

    public GltfRenderMaterial material() {
        return material;
    }

    public GltfRenderMaterial material(boolean shaderPackInUse) {
        return materialState.material(shaderPackInUse);
    }

    public RenderMaterialState materialState() {
        return materialState;
    }

    public List<GltfRenderMaterial> materials() {
        return materials;
    }

    public GunVisualState gunVisualState() {
        return gunVisualState;
    }

    public ModuleVisualState moduleVisualState() {
        return moduleVisualState;
    }

    public GunSlotVisibilityState visibilityState() {
        return visibilityState;
    }

    public boolean hasTransparentNodes() {
        return gunVisualState.hasTransparentNodes() || moduleVisualState.hasTransparentNodes();
    }

    public boolean transparent(String boneName, String meshName) {
        return gunVisualState.transparent(boneName, meshName)
                || moduleVisualState.transparent(boneName, meshName);
    }

    public boolean opaque(String boneName, String meshName) {
        return !transparent(boneName, meshName);
    }

    public List<GunVisualState.TransparentEntry> gunTransparentEntries() {
        return gunVisualState.transparentEntries();
    }

    private static RuntimeBoneRenderStatus[] createBoneStatuses(BoneIndexTable boneIndex) {
        if (boneIndex == null || boneIndex.empty()) return new RuntimeBoneRenderStatus[0];
        RuntimeBoneRenderStatus[] statuses = new RuntimeBoneRenderStatus[boneIndex.size()];
        for (int i = 0; i < statuses.length; i++) {
            statuses[i] = new RuntimeBoneRenderStatus(boneIndex.name(i));
        }
        return statuses;
    }
}
