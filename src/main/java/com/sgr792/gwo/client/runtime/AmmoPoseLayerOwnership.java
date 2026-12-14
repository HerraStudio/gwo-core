package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.client.GltfModelCache;

/** Resolves pose ownership for ammunition bones from the authored model hierarchy. */
public final class AmmoPoseLayerOwnership {
    private AmmoPoseLayerOwnership() {}

    public static boolean preservesAmmoDuringAction(String stateName,
            com.sgr792.gwo.content.GunDefinition.AnimationChannel channel) {
        // Belt-fed reloads retain the count-dependent deformation until the existing
        // visual-ammo insert marker supplies the replacement belt's round count.
        if (channel != null && channel.preserveAmmoPose()) return true;
        // Drawing, inspecting and dry firing do not replenish the belt. Only a reload
        // may replace the count-dependent pose with an authored feeding sequence.
        boolean reload = com.sgr792.gwo.animation.WeaponAnimationNames.isReload(stateName)
                || channel != null && "reload".equals(channel.layer());
        return !reload;
    }

    public static boolean actionOwnsChamberRound(GltfModelCache.BakedGltfModel model,
                                                  String graphLayer,
                                                  String boneName) {
        if (!"ammo_state".equals(graphLayer) || model == null || boneName == null || boneName.isBlank()) {
            return false;
        }
        return model.hasAncestor(boneName, "tag_mag_attach")
                && !model.hasAncestor(boneName, "j_mag1")
                && !model.hasAncestor(boneName, "j_mag2");
    }
}
