package com.sgr792.gwo.client.render.direct;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.arm.FirstPersonArmRenderState;
import com.sgr792.gwo.client.render.ammo.AmmoCartridgeBatchModel;
import com.sgr792.gwo.client.render.context.ModularRenderModel;
import com.sgr792.gwo.client.render.gpu.GltfRenderMaterial;
import com.sgr792.gwo.client.runtime.RuntimeBoneRenderStatus;
import com.sgr792.gwo.client.runtime.VisualAmmoState;
import java.util.Set;
import org.joml.Matrix4f;

/**
 * Reusable dynamic half of a {@link CompiledWeaponScene}. Arrays and matrices are allocated once
 * per compiled scene and then overwritten in place on the render thread.
 */
public final class FirstPersonFrameData {
    private final CompiledWeaponScene scene;
    private final Object cacheIdentity = new Object();
    private final Matrix4f weaponRootMatrix = new Matrix4f();
    private final Matrix4f[] modelRootMatrices;
    private final Matrix4f[] localBonePalette;
    private final NativeFramePose[] nativePoses;

    public record NativeFramePose(java.util.function.Supplier<com.sgr792.gwo.media.RuntimePose> pose,
            java.util.function.BiPredicate<String,String> visible) {
        public NativeFramePose { java.util.Objects.requireNonNull(pose); java.util.Objects.requireNonNull(visible); }
    }
    private final boolean[] visibility;
    private final float[] transparentAlpha;
    private final int[] modelPaletteBase;
    private final CartridgeFrameData[] cartridges;
    private final Object[] modulePoseData;
    private final boolean[] modulePoseResolved;
    private final ArmFrameData arms = new ArmFrameData();
    private long poseGeneration = Long.MIN_VALUE;
    private long frameSerial;
    private long visibilityGeneration;
    private boolean visibilityChanged;
    private int packedLight;
    private VisualAmmoState visualAmmo = VisualAmmoState.empty();
    private Set<String> occupiedSlots = Set.of();
    private float aimProgress;

    FirstPersonFrameData(CompiledWeaponScene scene) {
        this.scene = scene == null ? CompiledWeaponScene.EMPTY : scene;
        this.modelRootMatrices = matrices(this.scene.models().length);
        this.localBonePalette = new Matrix4f[this.scene.boneSlots().length];
        this.nativePoses = new NativeFramePose[this.scene.models().length];
        for (var slot : this.scene.boneSlots())
            if (!this.scene.models()[slot.modelIndex()].model().hasNativePose()) localBonePalette[slot.index()] = new Matrix4f();
        this.visibility = new boolean[this.scene.boneSlots().length];
        this.transparentAlpha = new float[this.scene.transparentDraws().length];
        this.modelPaletteBase = new int[this.scene.models().length];
        this.cartridges = new CartridgeFrameData[this.scene.models().length];
        this.modulePoseData = new Object[this.scene.models().length];
        this.modulePoseResolved = new boolean[this.scene.models().length];
        for (int i = 0; i < cartridges.length; i++) cartridges[i] = new CartridgeFrameData();
    }

    public void begin(Matrix4f weaponRoot, long poseGeneration, int packedLight,
                      VisualAmmoState visualAmmo, Set<String> occupiedSlots, float aimProgress) {
        if (weaponRoot == null) this.weaponRootMatrix.identity();
        else this.weaponRootMatrix.set(weaponRoot);
        this.poseGeneration = poseGeneration;
        this.packedLight = packedLight;
        this.visualAmmo = visualAmmo == null ? VisualAmmoState.empty() : visualAmmo;
        this.occupiedSlots = occupiedSlots == null ? Set.of() : occupiedSlots;
        this.aimProgress = Math.clamp(aimProgress, 0.0F, 1.0F);
        java.util.Arrays.fill(nativePoses, null);
        frameSerial++;
        visibilityChanged = false;
        java.util.Arrays.fill(transparentAlpha, 1.0F);
        for (CartridgeFrameData cartridge : cartridges) cartridge.clear();
        java.util.Arrays.fill(modulePoseData, null);
        java.util.Arrays.fill(modulePoseResolved, false);
    }

    public void setModelRoot(int modelIndex, Matrix4f matrix) {
        if (modelIndex < 0 || modelIndex >= modelRootMatrices.length) return;
        if (matrix == null) modelRootMatrices[modelIndex].identity();
        else modelRootMatrices[modelIndex].set(matrix);
    }

    public void setNativePose(int modelIndex, java.util.function.Supplier<com.sgr792.gwo.media.RuntimePose> pose,
                              java.util.function.BiPredicate<String,String> visible) {
        if (modelIndex < 0 || modelIndex >= nativePoses.length
                || !scene.models()[modelIndex].model().hasNativePose())
            throw new IllegalArgumentException("Native scene model required");
        nativePoses[modelIndex] = new NativeFramePose(pose, visible);
    }

    public NativeFramePose nativePose(int modelIndex) {
        if (modelIndex < 0 || modelIndex >= nativePoses.length) throw new IndexOutOfBoundsException(modelIndex);
        NativeFramePose pose = nativePoses[modelIndex];
        if (pose == null) throw new IllegalStateException("Native model frame pose has not been prepared");
        return pose;
    }

    public void setBone(int globalSlot, Matrix4f localMatrix, boolean visible) {
        if (globalSlot < 0 || globalSlot >= localBonePalette.length) return;
        if (localBonePalette[globalSlot] == null) throw new IllegalStateException("Native bone cannot enter Java palette");
        if (localMatrix == null) localBonePalette[globalSlot].identity();
        else if (localBonePalette[globalSlot] != localMatrix) localBonePalette[globalSlot].set(localMatrix);
        if (visibility[globalSlot] != visible) {
            visibility[globalSlot] = visible;
            visibilityChanged = true;
        }
    }

    public void finishVisibility() {
        if (visibilityChanged) visibilityGeneration++;
    }

    /** Identifies this frame storage without retaining its poses, item or compiled scene. */
    public Object cacheIdentity() {
        return cacheIdentity;
    }

    public long visibilityGeneration() {
        return visibilityGeneration;
    }

    public CompiledWeaponScene scene() {
        return scene;
    }

    public Matrix4f weaponRootMatrix() {
        return weaponRootMatrix;
    }

    public Matrix4f modelRootMatrix(int modelIndex) {
        return modelIndex < 0 || modelIndex >= modelRootMatrices.length
                ? null : modelRootMatrices[modelIndex];
    }

    public Matrix4f localBoneMatrix(int globalSlot) {
        if (globalSlot >= 0 && globalSlot < localBonePalette.length && localBonePalette[globalSlot] == null)
            throw new IllegalStateException("Native bone has no Java matrix");
        return globalSlot < 0 || globalSlot >= localBonePalette.length
                ? null : localBonePalette[globalSlot];
    }

    public boolean visible(int globalSlot) {
        return globalSlot >= 0 && globalSlot < visibility.length && visibility[globalSlot];
    }

    public void setTransparentAlpha(int drawIndex, float alpha) {
        if (drawIndex < 0 || drawIndex >= transparentAlpha.length) return;
        transparentAlpha[drawIndex] = Math.clamp(alpha, 0.0F, 1.0F);
    }

    public float transparentAlpha(int drawIndex) {
        return drawIndex < 0 || drawIndex >= transparentAlpha.length ? 1.0F : transparentAlpha[drawIndex];
    }

    public long poseGeneration() {
        return poseGeneration;
    }

    public long frameSerial() {
        return frameSerial;
    }

    public void setModelPaletteBase(int modelIndex, int base) {
        if (modelIndex >= 0 && modelIndex < modelPaletteBase.length) modelPaletteBase[modelIndex] = base;
    }

    public int modelPaletteBase(int modelIndex) {
        return modelIndex < 0 || modelIndex >= modelPaletteBase.length ? 0 : modelPaletteBase[modelIndex];
    }

    public int packedLight() {
        return packedLight;
    }

    public VisualAmmoState visualAmmo() {
        return visualAmmo;
    }

    public Set<String> occupiedSlots() {
        return occupiedSlots;
    }

    public float aimProgress() {
        return aimProgress;
    }

    public void setModulePoseData(int modelIndex, Object value) {
        if (modelIndex >= 0 && modelIndex < modulePoseData.length) {
            modulePoseData[modelIndex] = value;
            modulePoseResolved[modelIndex] = true;
        }
    }

    public Object modulePoseData(int modelIndex) {
        return modelIndex < 0 || modelIndex >= modulePoseData.length ? null : modulePoseData[modelIndex];
    }

    public boolean modulePoseResolved(int modelIndex) {
        return modelIndex >= 0 && modelIndex < modulePoseResolved.length && modulePoseResolved[modelIndex];
    }

    public void setArms(FirstPersonArmRenderState state, boolean shaderPack) {
        arms.update(state, shaderPack);
    }

    public ArmFrameData arms() {
        return arms;
    }

    public CartridgeFrameData cartridge(int modelIndex) {
        return modelIndex < 0 || modelIndex >= cartridges.length ? null : cartridges[modelIndex];
    }

    public CartridgeFrameData[] cartridges() {
        return cartridges;
    }

    private static Matrix4f[] matrices(int count) {
        Matrix4f[] matrices = new Matrix4f[Math.max(0, count)];
        for (int i = 0; i < matrices.length; i++) matrices[i] = new Matrix4f();
        return matrices;
    }

    /** Dynamic player-skin model; storage is rebuilt only when the selected arm GLB changes. */
    public static final class ArmFrameData {
        private com.sgr792.gwo.media.RuntimePose nativeOwner;
        private boolean slim;
        public com.sgr792.gwo.media.RuntimePose nativeOwner() { return nativeOwner; }
        public boolean slim() { return slim; }
        private GltfModelCache.BakedGltfModel model;
        private ModularRenderModel modularModel = ModularRenderModel.EMPTY;
        private GltfRenderMaterial material;
        private Matrix4f[] bonePalette = new Matrix4f[0];
        private boolean[] visibility = new boolean[0];
        private int paletteBase;

        private void update(FirstPersonArmRenderState state, boolean shaderPack) {
            if (state == null || state.model() == null || state.modularModel().empty()) {
                clear();
                return;
            }
            if (model != state.model() || modularModel != state.modularModel()) {
                model = state.model();
                modularModel = state.modularModel();
                bonePalette = matrices(modularModel.boneIndex().size());
                visibility = new boolean[bonePalette.length];
            }
            material = modularModel.material(shaderPack);
            nativeOwner = state.nativeOwner();
            slim = state.slim();
            if (nativeOwner != null) return;
            FirstPersonArmRenderState.ArmState left = state.left();
            FirstPersonArmRenderState.ArmState right = state.right();
            for (int index : modularModel.compiledModel().rigidPaletteBones()) {
                String boneName = modularModel.boneIndex().name(index);
                RuntimeBoneRenderStatus status = left.visible() && left.matches(boneName)
                        ? left.statusFor(boneName)
                        : right.visible() && right.matches(boneName) ? right.statusFor(boneName) : null;
                if (status == null) {
                    bonePalette[index].identity();
                    visibility[index] = false;
                } else {
                    bonePalette[index].set(status.global());
                    visibility[index] = status.visible();
                }
            }
        }

        private void clear() {
            model = null;
            nativeOwner = null;
            modularModel = ModularRenderModel.EMPTY;
            material = null;
            java.util.Arrays.fill(visibility, false);
        }

        public boolean present() {
            return model != null && !modularModel.empty() && material != null;
        }

        public GltfModelCache.BakedGltfModel model() {
            return model;
        }

        public ModularRenderModel modularModel() {
            return modularModel;
        }

        public GltfRenderMaterial material() {
            return material;
        }

        public Matrix4f boneMatrix(int index) {
            return index < 0 || index >= bonePalette.length ? null : bonePalette[index];
        }

        public boolean visible(int index) {
            return index >= 0 && index < visibility.length && visibility[index];
        }

        public int paletteBase() {
            return paletteBase;
        }

        public void setPaletteBase(int paletteBase) {
            this.paletteBase = Math.max(0, paletteBase);
        }
    }

    /** Reused dynamic cartridge batch for one installed magazine module. */
    public static final class CartridgeFrameData {
        private AmmoCartridgeBatchModel batch;
        private Matrix4f[] transforms = new Matrix4f[0];
        private int count;
        private int paletteBase;

        public void configure(AmmoCartridgeBatchModel next) {
            batch = next;
            count = 0;
            int capacity = next == null ? 0 : next.capacity();
            if (transforms.length < capacity) transforms = matrices(capacity);
        }

        public void add(Matrix4f transform) {
            if (batch == null || transform == null || count >= batch.capacity()) return;
            batch.copyDirectTransform(transform, transforms[count++]);
        }

        public void add(Matrix4f root, Matrix4f marker) {
            if (batch == null || root == null || marker == null || count >= batch.capacity()) return;
            Matrix4f destination = transforms[count++].set(root).mul(marker);
            batch.copyDirectTransform(destination, destination);
        }

        private void clear() {
            batch = null;
            count = 0;
            paletteBase = 0;
        }

        public boolean present() {
            return batch != null && batch.valid() && count > 0;
        }

        public AmmoCartridgeBatchModel batch() {
            return batch;
        }

        public Matrix4f transform(int index) {
            return index < 0 || index >= count ? null : transforms[index];
        }

        public int count() {
            return count;
        }

        public int paletteBase() {
            return paletteBase;
        }

        public void setPaletteBase(int paletteBase) {
            this.paletteBase = Math.max(0, paletteBase);
        }
    }
}
