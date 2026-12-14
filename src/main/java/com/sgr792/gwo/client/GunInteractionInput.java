package com.sgr792.gwo.client;

public final class GunInteractionInput {
    private GunInteractionInput() {}

    public static boolean shouldCancelGunInteraction(boolean holdingGun, boolean attack, boolean useItem,
                                                     boolean allowTargetedUse) {
        return holdingGun && (attack || useItem && !allowTargetedUse);
    }
}
