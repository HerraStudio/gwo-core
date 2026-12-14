package com.sgr792.gwo.client.render.direct;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.render.context.GunRenderObject;
import com.sgr792.gwo.client.render.context.GunVisualState;
import com.sgr792.gwo.client.render.context.ModularRenderModel;
import com.sgr792.gwo.client.render.context.ModuleRenderInstance;
import com.sgr792.gwo.client.render.context.ModuleRenderNode;
import com.sgr792.gwo.client.render.context.ModuleVisualState;
import com.sgr792.gwo.client.render.gpu.GltfRenderMaterial;
import com.sgr792.gwo.client.render.gpu.PbrBindingPolicy;
import com.sgr792.gwo.client.render.gpu.TransparencyPolicy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Immutable, CPU-only description of one complete first-person weapon assembly.
 *
 * <p>The compiler runs when {@link GunRenderObject} is built. It deliberately contains no pose,
 * animation time, sway or root transform, so a scene survives every ordinary rendered frame.
 * DIRECT renderers consume the primitive indices and flat arrays without rebuilding a module
 * graph or allocating render commands.</p>
 */
public final class CompiledWeaponScene {
    public static final CompiledWeaponScene EMPTY = new CompiledWeaponScene(
            GunRenderObject.EMPTY_IDENTITY, new ModelDescriptor[0], new MaterialDescriptor[0],
            new DrawDescriptor[0], new DrawDescriptor[0], new DrawBatchDescriptor[0],
            new DrawBatchDescriptor[0], new BoneSlot[0],
            new SpecialDrawDescriptor[0], false);

    public enum SourceKind {
        RECEIVER,
        MODULE,
        ARMS
    }

    public enum DrawPass {
        OPAQUE,
        TRANSPARENT
    }

    public enum SpecialKind {
        ARMS,
        LASER,
        MUZZLE_FLASH,
        RETICLE,
        OPTICAL_LENS,
        SCOPE_STENCIL,
        PLAYER_AVATAR,
        PLAYER_NAMEPLATE,
        CHARM
    }

    public record RasterStateKey(boolean transparent,
                                 boolean depthWrite,
                                 boolean depthTest,
                                 boolean doubleSided) {
        public static RasterStateKey of(GltfRenderMaterial material) {
            if (material == null) {
                return new RasterStateKey(false, true, true, false);
            }
            return new RasterStateKey(TransparencyPolicy.isTransparent(material), material.depthWrite(),
                    material.depthTest(), material.doubleSided());
        }
    }

    public record MaterialDescriptor(int index,
                                     GltfRenderMaterial authored,
                                     GltfRenderMaterial vanilla,
                                     RasterStateKey rasterState) {
        public GltfRenderMaterial routed(boolean shaderPack) {
            return PbrBindingPolicy.route(authored, vanilla, shaderPack);
        }
    }

    public record ModelDescriptor(int index,
                                  SourceKind source,
                                  String nodeId,
                                  int parentModelIndex,
                                  int parentBoneIndex,
                                  int boneBase,
                                  int boneCount,
                                  int meshCount,
                                  GltfModelCache.BakedGltfModel model,
                                  ModularRenderModel modularModel) {
    }

    public record DrawDescriptor(int index,
                                 DrawPass pass,
                                 int modelIndex,
                                 int materialIndex,
                                 int boneBase,
                                 int boneCount,
                                 List<String> nodeNames,
                                 Set<String> matchedMeshNames,
                                 boolean opticalSurface) {
        public DrawDescriptor {
            nodeNames = nodeNames == null ? List.of() : List.copyOf(nodeNames);
            matchedMeshNames = matchedMeshNames == null ? Set.of() : Set.copyOf(matchedMeshNames);
        }
    }

    /** Stable draw grouping consumed directly by the shared scene VBO. */
    public record DrawBatchDescriptor(DrawPass pass, int materialIndex, int[] drawIndices) {
        public DrawBatchDescriptor {
            drawIndices = drawIndices == null ? new int[0] : drawIndices.clone();
        }

        @Override
        public int[] drawIndices() {
            return drawIndices.clone();
        }
    }

    public record BoneSlot(int index, int modelIndex, int localIndex, String name) {
        public BoneSlot {
            name = name == null ? "" : name;
        }
    }

    public record SpecialDrawDescriptor(int index,
                                        SpecialKind kind,
                                        int modelIndex,
                                        int boneSlot,
                                        String nodeName) {
        public SpecialDrawDescriptor {
            nodeName = nodeName == null ? "" : nodeName;
        }
    }

    /** Only immutable inputs to the uploaded geometry and its draw tables. */
    public record GpuLayout(long resourceVersion, boolean shaderPackRoute,
                            List<GltfModelCache.BakedGltfModel> models, List<BoneSlot> bones,
                            List<MaterialDescriptor> materials, List<DrawDescriptor> opaque,
                            List<DrawDescriptor> transparent, List<SpecialDrawDescriptor> specials) {
    }

    private final GunRenderObject.RenderObjectIdentity identity;
    private final ModelDescriptor[] models;
    private final MaterialDescriptor[] materials;
    private final DrawDescriptor[] opaqueDraws;
    private final DrawDescriptor[] transparentDraws;
    private final DrawBatchDescriptor[] opaqueBatches;
    private final DrawBatchDescriptor[] transparentBatches;
    private final BoneSlot[] boneSlots;
    private final SpecialDrawDescriptor[] specialDraws;
    private final boolean shaderPackRoute;
    private final GpuLayout gpuLayout;
    private final int maxModelSegments;
    private final int javaSegments;
    // The scene owns its frames. A render thread's ThreadLocal map must not keep discarded scenes alive.
    private final Map<Thread, FirstPersonFrameData> frames = new WeakHashMap<>();

    private CompiledWeaponScene(GunRenderObject.RenderObjectIdentity identity,
                                ModelDescriptor[] models,
                                MaterialDescriptor[] materials,
                                DrawDescriptor[] opaqueDraws,
                                DrawDescriptor[] transparentDraws,
                                DrawBatchDescriptor[] opaqueBatches,
                                DrawBatchDescriptor[] transparentBatches,
                                BoneSlot[] boneSlots,
                                SpecialDrawDescriptor[] specialDraws,
                                boolean shaderPackRoute) {
        this.identity = identity == null ? GunRenderObject.EMPTY_IDENTITY : identity;
        this.models = models;
        this.materials = materials;
        this.opaqueDraws = opaqueDraws;
        this.transparentDraws = transparentDraws;
        this.opaqueBatches = opaqueBatches;
        this.transparentBatches = transparentBatches;
        this.boneSlots = boneSlots;
        this.specialDraws = specialDraws;
        this.shaderPackRoute = shaderPackRoute;
        List<GltfModelCache.BakedGltfModel> bakedModels = new ArrayList<>(models.length);
        int maxSegments = 0;
        int javaCount = 0;
        for (ModelDescriptor descriptor : models) {
            var model = descriptor.model();
            bakedModels.add(model);
            var mesh = model.boneMeshModel();
            if (mesh == null || mesh.isEmpty()) {
                maxSegments = Integer.MAX_VALUE;
                continue;
            }
            int count = mesh.renderableSegments().size();
            maxSegments = Math.max(maxSegments, count);
            if (!model.hasNativePose()) javaCount += count;
        }
        this.maxModelSegments = maxSegments;
        this.javaSegments = javaCount;
        this.gpuLayout = new GpuLayout(this.identity.resourceReloadVersion(), shaderPackRoute,
                List.copyOf(bakedModels), List.of(boneSlots), List.of(materials),
                List.of(opaqueDraws), List.of(transparentDraws), List.of(specialDraws));
    }

    public static CompiledWeaponScene compile(GunRenderObject.RenderObjectIdentity identity,
                                              ModularRenderModel receiver,
                                              List<ModuleRenderNode> moduleNodes) {
        if (receiver == null || receiver.empty()) return EMPTY;
        Builder builder = new Builder(identity);
        builder.addModel(SourceKind.RECEIVER, "receiver", -1, -1, receiver,
                receiver.material(), receiver.gunVisualState(), null);

        Map<String, Integer> modelByNode = new LinkedHashMap<>();
        modelByNode.put("receiver", 0);
        if (moduleNodes != null) {
            for (ModuleRenderNode node : moduleNodes) {
                if (node == null || node.instance() == null) continue;
                ModuleRenderInstance instance = node.instance();
                ModularRenderModel model = instance.modularModel();
                if (model == null || model.empty()) continue;
                int parentModel = modelByNode.getOrDefault(node.parentNodeId(), 0);
                int modelIndex = builder.addModel(SourceKind.MODULE, node.nodeId(), parentModel,
                        node.parentBoneIndex(), model, instance.material(), null, instance.visualState());
                modelByNode.put(node.nodeId(), modelIndex);
            }
        }
        builder.addGlobalSpecials();
        return builder.build();
    }

    public GunRenderObject.RenderObjectIdentity identity() {
        return identity;
    }

    public ModelDescriptor[] models() {
        return models;
    }

    public MaterialDescriptor[] materials() {
        return materials;
    }

    public DrawDescriptor[] opaqueDraws() {
        return opaqueDraws;
    }

    public DrawDescriptor[] transparentDraws() {
        return transparentDraws;
    }

    public DrawBatchDescriptor[] opaqueBatches() {
        return opaqueBatches;
    }

    public DrawBatchDescriptor[] transparentBatches() {
        return transparentBatches;
    }

    public BoneSlot[] boneSlots() {
        return boneSlots;
    }

    public SpecialDrawDescriptor[] specialDraws() {
        return specialDraws;
    }

    public boolean matchesSpecialSurface(SpecialKind kind, int modelIndex, String bone, String mesh) {
        for (var special : specialDraws) {
            if (special.kind() != kind || special.modelIndex() != modelIndex) continue;
            if (special.nodeName().equals(bone) || special.nodeName().equals(mesh)) return true;
            if (special.boneSlot() >= 0 && special.boneSlot() < boneSlots.length
                    && boneSlots[special.boneSlot()].name().equals(bone)) return true;
        }
        return false;
    }

    public boolean shaderPackRoute() {
        return shaderPackRoute;
    }

    /** Static geometry limits. Hands and visible cartridges are checked at draw time. */
    public boolean supportsSegmentLimit(int limit) {
        return !empty() && maxModelSegments != Integer.MAX_VALUE && maxModelSegments <= limit;
    }

    public int javaSegments() { return javaSegments; }

    public GpuLayout gpuLayout() {
        return gpuLayout;
    }

    public synchronized FirstPersonFrameData frameData() {
        Thread thread = Thread.currentThread();
        FirstPersonFrameData frame = frames.get(thread);
        if (frame == null) {
            frame = new FirstPersonFrameData(this);
            frames.put(thread, frame);
        }
        return frame;
    }

    public boolean empty() {
        return models.length == 0;
    }

    public boolean coversModelCount(int expected) {
        return models.length == Math.max(0, expected);
    }

    private static final class Builder {
        private final GunRenderObject.RenderObjectIdentity identity;
        private final boolean shaderPack;
        private final List<ModelDescriptor> models = new ArrayList<>();
        private final List<MaterialDescriptor> materials = new ArrayList<>();
        private final Map<GltfRenderMaterial, Integer> materialIndices = new LinkedHashMap<>();
        private final List<DrawDescriptor> opaque = new ArrayList<>();
        private final List<DrawDescriptor> transparent = new ArrayList<>();
        private final List<BoneSlot> bones = new ArrayList<>();
        private final List<SpecialDrawDescriptor> specials = new ArrayList<>();
        private final Set<String> specialKeys = new LinkedHashSet<>();

        private Builder(GunRenderObject.RenderObjectIdentity identity) {
            this.identity = identity == null ? GunRenderObject.EMPTY_IDENTITY : identity;
            this.shaderPack = "shader:on".equals(this.identity.shaderPackState());
        }

        private int addModel(SourceKind source, String nodeId, int parentModelIndex, int parentBoneIndex,
                             ModularRenderModel model, GltfRenderMaterial baseMaterial,
                             GunVisualState gunVisual, ModuleVisualState moduleVisual) {
            int modelIndex = models.size();
            int boneBase = bones.size();
            List<String> boneNames = model.boneIndex().names();
            for (int i = 0; i < boneNames.size(); i++) {
                bones.add(new BoneSlot(bones.size(), modelIndex, i, boneNames.get(i)));
            }
            ModelDescriptor descriptor = new ModelDescriptor(modelIndex, source, nodeId,
                    parentModelIndex, parentBoneIndex, boneBase, boneNames.size(),
                    model.meshBuffers().size(), model.model(), model);
            models.add(descriptor);

            // Keep the complete authored material in the compiled scene. Shader-pack state is
            // runtime state and may change without a resource reload; baking the vanilla-stripped
            // variant here permanently loses the normal/specular sidecars for a cached scene.
            int baseIndex = materialIndex(baseMaterial);
            Set<String> opaqueMeshes = opaqueMeshNames(model, gunVisual, moduleVisual);
            if (source == SourceKind.RECEIVER && !model.model().hasNativePose()) {
                var deformable = com.sgr792.gwo.client.render.gpu.WeightedGltfMeshRenderer.deformingMeshes(model.model());
                opaqueMeshes = opaqueMeshes.stream().filter(name -> !deformable.contains(name))
                        .collect(java.util.stream.Collectors.toUnmodifiableSet());
            }
            if (source == SourceKind.MODULE && !model.model().hasNativePose()) {
                var deformable = com.sgr792.gwo.client.DeformableModuleRenderer.meshes(model.model());
                opaqueMeshes = opaqueMeshes.stream().filter(name -> !deformable.contains(name)).collect(java.util.stream.Collectors.toUnmodifiableSet());
            }
            opaque.add(new DrawDescriptor(opaque.size(), DrawPass.OPAQUE, modelIndex, baseIndex,
                    boneBase, boneNames.size(), List.of(), opaqueMeshes, false));

            if (gunVisual != null) {
                for (GunVisualState.TransparentEntry entry : gunVisual.transparentEntries()) {
                    Set<String> rigidMeshes = entry.matchedMeshNames().stream()
                            .filter(name -> model.model().hasNativePose() || !com.sgr792.gwo.client.render.gpu.WeightedGltfMeshRenderer
                                    .deforms(model.model(), name))
                            .collect(java.util.stream.Collectors.toUnmodifiableSet());
                    if (!rigidMeshes.isEmpty()) {
                        addTransparent(descriptor, entry.material(true), entry.nodeNames(), rigidMeshes, false);
                    }
                }
            }
            if (moduleVisual != null) {
                for (ModuleVisualState.TransparentEntry entry : moduleVisual.transparentEntries()) {
                    if (moduleVisual.scopeOpticalEntry(entry)) {
                        for (String name : entry.nodeNames()) {
                            addSpecial(SpecialKind.SCOPE_STENCIL, modelIndex,
                                    globalBoneSlot(descriptor, name), name);
                        }
                        continue;
                    }
                    Set<String> rigidMeshes = entry.matchedMeshNames().stream()
                            .filter(name -> model.model().hasNativePose() || !com.sgr792.gwo.client.render.gpu.WeightedGltfMeshRenderer.deforms(model.model(), name))
                            .collect(java.util.stream.Collectors.toUnmodifiableSet());
                    if (!rigidMeshes.isEmpty()) addTransparent(descriptor, entry.material(true), entry.nodeNames(),
                            rigidMeshes, moduleVisual.opticalSurfaceEntry(entry));
                }
                if (moduleVisual.hasReticleMeshConfig()) {
                    addSpecial(SpecialKind.RETICLE, modelIndex, -1, nodeId);
                }
            }
            compileNamedSpecials(descriptor);
            return modelIndex;
        }

        private static Set<String> opaqueMeshNames(ModularRenderModel model,
                                                   GunVisualState gunVisual,
                                                   ModuleVisualState moduleVisual) {
            if (model == null || model.model() == null || model.model().boneMeshModel() == null) {
                return Set.of();
            }
            LinkedHashSet<String> names = new LinkedHashSet<>();
            for (var segment : model.model().boneMeshModel().renderableSegments()) {
                String boneName = segment.boneName();
                String meshName = segment.meshName();
                if (gunVisual != null && gunVisual.transparent(boneName, meshName)) continue;
                if (moduleVisual != null && (moduleVisual.transparent(boneName, meshName)
                        || moduleVisual.sightOverlayMeshBone(boneName, model.model())
                        || moduleVisual.sightOverlayMeshBone(meshName, model.model()))) continue;
                String boneLower = boneName == null ? "" : boneName.toLowerCase(Locale.ROOT);
                String meshLower = meshName == null ? "" : meshName.toLowerCase(Locale.ROOT);
                if (specialKind(boneLower) == SpecialKind.PLAYER_AVATAR
                        || specialKind(boneLower) == SpecialKind.PLAYER_NAMEPLATE
                        || specialKind(meshLower) == SpecialKind.PLAYER_AVATAR
                        || specialKind(meshLower) == SpecialKind.PLAYER_NAMEPLATE) continue;
                names.add(meshName);
            }
            return Set.copyOf(names);
        }

        private void addTransparent(ModelDescriptor model, GltfRenderMaterial material,
                                    List<String> nodeNames, Set<String> meshNames,
                                    boolean opticalSurface) {
            int materialIndex = materialIndex(material);
            transparent.add(new DrawDescriptor(transparent.size(), DrawPass.TRANSPARENT, model.index(),
                    materialIndex, model.boneBase(), model.boneCount(), nodeNames, meshNames,
                    opticalSurface));
        }

        private int materialIndex(GltfRenderMaterial material) {
            Integer existing = materialIndices.get(material);
            if (existing != null) return existing;
            int index = materials.size();
            GltfRenderMaterial vanilla = material == null ? null : material.forShaderPack(false);
            materials.add(new MaterialDescriptor(index, material, vanilla, RasterStateKey.of(material)));
            materialIndices.put(material, index);
            return index;
        }

        private void compileNamedSpecials(ModelDescriptor descriptor) {
            for (String boneName : descriptor.modularModel().boneIndex().names()) {
                SpecialKind kind = specialKind(normalizeName(boneName));
                if (kind != null) {
                    addSpecial(kind, descriptor.index(),
                            globalBoneSlot(descriptor, boneName), boneName);
                }
            }
            if (descriptor.model() == null || descriptor.model().boneMeshModel() == null) return;
            for (var segment : descriptor.model().boneMeshModel().renderableSegments()) {
                String meshName = segment.meshName();
                SpecialKind meshKind = specialKind(normalizeName(meshName));
                if (meshKind != null) {
                    // Mesh-authored special surfaces may share a generic bone with ordinary
                    // geometry. Match the mesh name only; a bone-slot match would draw every
                    // sibling mesh as the avatar, nameplate, lens, or reticle.
                    addSpecial(meshKind, descriptor.index(), -1, meshName);
                }
            }
        }

        private static String normalizeName(String name) {
            return name == null ? "" : name.toLowerCase(Locale.ROOT);
        }

        private static SpecialKind specialKind(String name) {
            if (name.contains("nameplate")) return SpecialKind.PLAYER_NAMEPLATE;
            if (name.contains("avatar_head") || name.contains("player_head")) return SpecialKind.PLAYER_AVATAR;
            if (name.contains("reticle")) return SpecialKind.RETICLE;
            if (name.contains("stencil") || name.contains("scope_optical")) return SpecialKind.SCOPE_STENCIL;
            if (name.contains("lens") || name.contains("lense")) return SpecialKind.OPTICAL_LENS;
            if (name.contains("laser")) return SpecialKind.LASER;
            if (name.equals("tag_flash") || name.contains("muzzle")) return SpecialKind.MUZZLE_FLASH;
            if (name.contains("charm") || name.contains("cosmetic")) return SpecialKind.CHARM;
            return null;
        }

        private int globalBoneSlot(ModelDescriptor model, String boneName) {
            int local = model.modularModel().boneIndex().indexOf(boneName);
            return local < 0 ? -1 : model.boneBase() + local;
        }

        private void addSpecial(SpecialKind kind, int modelIndex, int boneSlot, String nodeName) {
            String key = kind + "|" + modelIndex + "|" + boneSlot + "|" + nodeName;
            if (!specialKeys.add(key)) return;
            specials.add(new SpecialDrawDescriptor(specials.size(), kind, modelIndex, boneSlot, nodeName));
        }

        private void addGlobalSpecials() {
            addSpecial(SpecialKind.ARMS, -1, -1, "arms");
            addSpecial(SpecialKind.LASER, -1, -1, "first_person_laser");
            addSpecial(SpecialKind.MUZZLE_FLASH, -1, -1, "first_person_muzzle_flash");
        }

        private CompiledWeaponScene build() {
            DrawDescriptor[] opaqueDraws = opaque.toArray(DrawDescriptor[]::new);
            DrawDescriptor[] transparentDraws = transparent.toArray(DrawDescriptor[]::new);
            return new CompiledWeaponScene(identity,
                    models.toArray(ModelDescriptor[]::new),
                    materials.toArray(MaterialDescriptor[]::new),
                    opaqueDraws, transparentDraws,
                    compileBatches(DrawPass.OPAQUE, opaqueDraws),
                    compileBatches(DrawPass.TRANSPARENT, transparentDraws),
                    bones.toArray(BoneSlot[]::new),
                    specials.toArray(SpecialDrawDescriptor[]::new), shaderPack);
        }
    }

    static DrawBatchDescriptor[] compileBatches(DrawPass pass, DrawDescriptor[] draws) {
        if (draws == null || draws.length == 0) return new DrawBatchDescriptor[0];
        if (pass == DrawPass.TRANSPARENT) {
            DrawBatchDescriptor[] result = new DrawBatchDescriptor[draws.length];
            for (int i = 0; i < draws.length; i++) {
                result[i] = new DrawBatchDescriptor(pass, draws[i].materialIndex(),
                        new int[] {draws[i].index()});
            }
            return result;
        }
        Map<Integer, List<Integer>> grouped = new LinkedHashMap<>();
        for (DrawDescriptor draw : draws) {
            grouped.computeIfAbsent(draw.materialIndex(), ignored -> new ArrayList<>()).add(draw.index());
        }
        DrawBatchDescriptor[] result = new DrawBatchDescriptor[grouped.size()];
        int batch = 0;
        for (Map.Entry<Integer, List<Integer>> entry : grouped.entrySet()) {
            int[] indices = new int[entry.getValue().size()];
            for (int i = 0; i < indices.length; i++) indices[i] = entry.getValue().get(i);
            result[batch++] = new DrawBatchDescriptor(pass, entry.getKey(), indices);
        }
        return result;
    }
}
