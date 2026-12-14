package com.sgr792.gwo.client.arm;

import com.sgr792.gwo.client.GltfModelCache;
import java.util.HashMap;
import java.util.Map;
import org.joml.Matrix4f;

public final class BufferedPlayerArmModel {
    private static final Map<GltfModelCache.BakedGltfModel, BufferedPlayerArmModel> CACHE = new HashMap<>();

    private final GltfModelCache.BakedGltfModel model;
    private final Arm left;
    private final Arm right;

    private BufferedPlayerArmModel(GltfModelCache.BakedGltfModel model, IndependentArmHandlerModel handler) {
        this.model = model;
        this.left = new Arm(handler, false);
        this.right = new Arm(handler, true);
    }

    public static BufferedPlayerArmModel get(GltfModelCache.BakedGltfModel model) {
        return CACHE.computeIfAbsent(model, key -> new BufferedPlayerArmModel(key, IndependentArmHandlerModel.get(key)));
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
        return arm(rightArm).basePart(slim).jointIndex();
    }

    public int layerJointIndex(boolean rightArm, boolean slim) {
        return arm(rightArm).layerPart(slim).jointIndex();
    }

    public String jointName(boolean rightArm, boolean slim) {
        return arm(rightArm).basePart(slim).jointName();
    }

    public String layerJointName(boolean rightArm, boolean slim) {
        return arm(rightArm).layerPart(slim).jointName();
    }

    String normalizedJointName(boolean rightArm, boolean slim, boolean layer) {
        Arm arm = arm(rightArm);
        return (layer ? arm.layerPart(slim) : arm.basePart(slim)).normalizedName;
    }

    public Matrix4f pose(boolean rightArm, boolean slim, Matrix4f holderPose,
                         Matrix4f sourceHolderBind, Matrix4f target) {
        return arm(rightArm).basePart(slim).pose(holderPose, sourceHolderBind, target);
    }

    public Matrix4f layerPose(boolean rightArm, boolean slim, Matrix4f holderPose,
                              Matrix4f sourceHolderBind, Matrix4f target) {
        return arm(rightArm).layerPart(slim).pose(holderPose, sourceHolderBind, target);
    }

    private Arm arm(boolean rightArm) {
        return rightArm ? right : left;
    }

    private static final class Arm {
        private final IndependentArmHandlerModel handler;
        private final boolean rightArm;
        private final ArmPart male;
        private final ArmPart slim;
        private final ArmPart maleLayer;
        private final ArmPart slimLayer;

        private Arm(IndependentArmHandlerModel handler, boolean rightArm) {
            this.handler = handler;
            this.rightArm = rightArm;
            this.male = new ArmPart(handler, rightArm, false, false);
            this.slim = new ArmPart(handler, rightArm, true, false);
            this.maleLayer = new ArmPart(handler, rightArm, false, true);
            this.slimLayer = new ArmPart(handler, rightArm, true, true);
        }

        private boolean has() {
            return handler.has(rightArm);
        }

        private ArmPart basePart(boolean slim) {
            return slim ? this.slim : male;
        }

        private ArmPart layerPart(boolean slim) {
            return slim ? slimLayer : maleLayer;
        }
    }

    private static final class ArmPart {
        private final IndependentArmHandlerModel handler;
        private final boolean rightArm;
        private final boolean slim;
        private final boolean layer;
        private final String normalizedName;

        private ArmPart(IndependentArmHandlerModel handler, boolean rightArm, boolean slim, boolean layer) {
            this.handler = handler;
            this.rightArm = rightArm;
            this.slim = slim;
            this.layer = layer;
            this.normalizedName = normalizeBoneName(jointName());
        }

        private static String normalizeBoneName(String name) {
            StringBuilder builder = new StringBuilder(name.length());
            for (int i = 0; i < name.length(); i++) {
                char c = Character.toLowerCase(name.charAt(i));
                if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                    builder.append(c);
                }
            }
            return builder.toString();
        }

        private int jointIndex() {
            return layer ? handler.layerJointIndex(rightArm, slim) : handler.jointIndex(rightArm, slim);
        }

        private String jointName() {
            return layer ? handler.layerJointName(rightArm, slim) : handler.jointName(rightArm, slim);
        }

        private Matrix4f pose(Matrix4f holderPose, Matrix4f sourceHolderBind, Matrix4f target) {
            return layer ? handler.layerPose(rightArm, slim, holderPose, sourceHolderBind, target)
                    : handler.pose(rightArm, slim, holderPose, sourceHolderBind, target);
        }
    }
}
