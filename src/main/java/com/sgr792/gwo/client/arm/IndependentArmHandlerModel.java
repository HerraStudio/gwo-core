package com.sgr792.gwo.client.arm;

import com.sgr792.gwo.client.GltfModelCache;
import java.util.HashMap;
import java.util.Map;
import org.joml.Matrix4f;

public final class IndependentArmHandlerModel {
    private static final Map<GltfModelCache.BakedGltfModel, IndependentArmHandlerModel> CACHE = new HashMap<>();

    private final GltfModelCache.BakedGltfModel model;
    private final Arm left;
    private final Arm right;

    private IndependentArmHandlerModel(GltfModelCache.BakedGltfModel model) {
        this.model = model;
        this.left = new Arm(false, model);
        this.right = new Arm(true, model);
    }

    public static IndependentArmHandlerModel get(GltfModelCache.BakedGltfModel model) {
        return CACHE.computeIfAbsent(model, IndependentArmHandlerModel::new);
    }

    public static void clear() {
        CACHE.clear();
    }

    public GltfModelCache.BakedGltfModel model() {
        return model;
    }

    public boolean has(boolean rightArm) {
        return arm(rightArm).has();
    }

    public int jointIndex(boolean rightArm, boolean slim) {
        return arm(rightArm).jointIndex(slim);
    }

    public int layerJointIndex(boolean rightArm, boolean slim) {
        return arm(rightArm).layerJointIndex(slim);
    }

    public String jointName(boolean rightArm, boolean slim) {
        return arm(rightArm).jointName(slim);
    }

    public String layerJointName(boolean rightArm, boolean slim) {
        return arm(rightArm).layerJointName(slim);
    }

    public Matrix4f pose(boolean rightArm, boolean slim, Matrix4f holderPose,
                         Matrix4f sourceHolderBind, Matrix4f target) {
        Arm arm = arm(rightArm);
        return pose(arm, arm.relative(slim), arm.bind(slim), holderPose, sourceHolderBind, target);
    }

    public Matrix4f layerPose(boolean rightArm, boolean slim, Matrix4f holderPose,
                              Matrix4f sourceHolderBind, Matrix4f target) {
        Arm arm = arm(rightArm);
        return pose(arm, arm.layerRelative(slim), arm.layerBind(slim),
                holderPose, sourceHolderBind, target);
    }

    private static Matrix4f pose(Arm arm, Matrix4f relativeBind, Matrix4f destinationBind,
                                 Matrix4f holderPose, Matrix4f sourceHolderBind, Matrix4f target) {
        if (relativeBind == null || arm.skin() == null) {
            return target.identity();
        }
        if (sourceHolderBind != null && destinationBind != null
                && sourceHolderBind.isFinite() && destinationBind.isFinite()
                && Math.abs(sourceHolderBind.determinant()) >= 1.0E-8F) {
            return retargetSkinPose(holderPose, sourceHolderBind, destinationBind, target);
        }
        return target.set(holderPose).mul(relativeBind);
    }

    static Matrix4f retargetSkinPose(Matrix4f animatedSourcePose,
                                     Matrix4f sourceBind,
                                     Matrix4f destinationBind,
                                     Matrix4f target) {
        return target.set(animatedSourcePose)
                .mul(new Matrix4f(sourceBind).invert())
                .mul(destinationBind);
    }

    private Arm arm(boolean rightArm) {
        return rightArm ? right : left;
    }

    private static final class Arm {
        private final String maleName;
        private final String slimName;
        private final String maleLayerName;
        private final String slimLayerName;
        private final GltfModelCache.Skin skin;
        private final int maleIndex;
        private final int slimIndex;
        private final int maleLayerIndex;
        private final int slimLayerIndex;
        private final Matrix4f maleRelative;
        private final Matrix4f slimRelative;
        private final Matrix4f maleLayerRelative;
        private final Matrix4f slimLayerRelative;
        private final Matrix4f maleBind;
        private final Matrix4f slimBind;
        private final Matrix4f maleLayerBind;
        private final Matrix4f slimLayerBind;

        private Arm(boolean right, GltfModelCache.BakedGltfModel model) {
            this.maleName = right ? "R_MALE" : "L_MALE";
            this.slimName = right ? "R_SLIM" : "L_SLIM";
            this.maleLayerName = right ? "R_MALE_LAYER" : "L_MALE_LAYER";
            this.slimLayerName = right ? "R_SLIM_LAYER" : "L_SLIM_LAYER";
            String holderName = right ? "RIGHT_ARM" : "LEFT_ARM";
            GltfModelCache.Skin foundSkin = null;
            int foundMale = -1;
            int foundSlim = -1;
            int foundMaleLayer = -1;
            int foundSlimLayer = -1;
            int foundHolder = -1;
            for (GltfModelCache.NodeMesh nodeMesh : model.nodeMeshes()) {
                if (nodeMesh.skinIndex() < 0) continue;
                GltfModelCache.Skin candidate = model.skin(nodeMesh.skinIndex());
                if (candidate == null) continue;
                int male = jointIndex(candidate, maleName);
                int slim = jointIndex(candidate, slimName);
                int holder = jointIndex(candidate, holderName);
                if (male >= 0 && slim >= 0 && holder >= 0) {
                    foundSkin = candidate;
                    foundMale = male;
                    foundSlim = slim;
                    foundMaleLayer = jointIndex(candidate, maleLayerName);
                    foundSlimLayer = jointIndex(candidate, slimLayerName);
                    foundHolder = holder;
                    break;
                }
            }
            this.skin = foundSkin;
            this.maleIndex = foundMale;
            this.slimIndex = foundSlim;
            this.maleLayerIndex = foundMaleLayer;
            this.slimLayerIndex = foundSlimLayer;
            this.maleRelative = relativeBind(foundSkin, foundHolder, foundMale);
            this.slimRelative = relativeBind(foundSkin, foundHolder, foundSlim);
            this.maleLayerRelative = relativeBind(foundSkin, foundHolder, foundMaleLayer);
            this.slimLayerRelative = relativeBind(foundSkin, foundHolder, foundSlimLayer);
            this.maleBind = bind(foundSkin, foundMale);
            this.slimBind = bind(foundSkin, foundSlim);
            this.maleLayerBind = bind(foundSkin, foundMaleLayer);
            this.slimLayerBind = bind(foundSkin, foundSlimLayer);
        }

        private boolean has() {
            return skin != null && maleIndex >= 0 && slimIndex >= 0;
        }

        private GltfModelCache.Skin skin() {
            return skin;
        }

        private int jointIndex(boolean slim) {
            return slim ? slimIndex : maleIndex;
        }

        private int layerJointIndex(boolean slim) {
            return slim ? slimLayerIndex : maleLayerIndex;
        }

        private String jointName(boolean slim) {
            return slim ? slimName : maleName;
        }

        private String layerJointName(boolean slim) {
            return slim ? slimLayerName : maleLayerName;
        }

        private Matrix4f relative(boolean slim) {
            return slim ? slimRelative : maleRelative;
        }

        private Matrix4f layerRelative(boolean slim) {
            return slim ? slimLayerRelative : maleLayerRelative;
        }

        private Matrix4f bind(boolean slim) {
            return slim ? slimBind : maleBind;
        }

        private Matrix4f layerBind(boolean slim) {
            return slim ? slimLayerBind : maleLayerBind;
        }

        private static int jointIndex(GltfModelCache.Skin skin, String jointName) {
            for (int i = 0; i < skin.joints().size(); i++) {
                if (jointName.equals(skin.joints().get(i))) {
                    return i;
                }
            }
            return -1;
        }

        private static Matrix4f relativeBind(GltfModelCache.Skin skin, int holderIndex, int partIndex) {
            if (skin == null || holderIndex < 0 || partIndex < 0
                    || holderIndex >= skin.inverseBindMatrices().size()
                    || partIndex >= skin.inverseBindMatrices().size()) {
                return null;
            }
            Matrix4f holderGlobal = new Matrix4f(skin.inverseBindMatrices().get(holderIndex)).invert();
            Matrix4f partGlobal = new Matrix4f(skin.inverseBindMatrices().get(partIndex)).invert();
            return holderGlobal.invert().mul(partGlobal);
        }

        private static Matrix4f bind(GltfModelCache.Skin skin, int partIndex) {
            if (skin == null || partIndex < 0 || partIndex >= skin.inverseBindMatrices().size()) {
                return null;
            }
            return new Matrix4f(skin.inverseBindMatrices().get(partIndex)).invert();
        }
    }
}
