package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.content.GunDefinition;
import net.minecraft.world.item.ItemStack;

public final class HolsterAnimationSelector {
    private HolsterAnimationSelector() {
    }

    public static String select(GunDefinition definition, int ammo) {
        return select(null, definition, ammo);
    }

    public static String select(ItemStack stack, GunDefinition definition, int ammo) {
        String fallback;
        if (ammo <= 0 && supportsEmptyHolster(definition)) {
            fallback = GunAnimationHandler.HOLSTER_EMPTY;
        } else {
            fallback = GunAnimationHandler.HOLSTER;
        }
        AnimationStateSelector.Context context = AnimationStateSelector.Context
                .capture(stack, definition, false)
                .withShot(ammo, false, false);
        return AnimationStateSelector.resolve("drop", fallback, stack, definition, context).state();
    }

    private static boolean supportsEmptyHolster(GunDefinition definition) {
        return definition != null && (definition.animationClips().containsKey(GunAnimationHandler.HOLSTER_EMPTY)
                || definition.animationController().channel(GunAnimationHandler.HOLSTER_EMPTY) != null);
    }

    /** Optional holsters have no synthetic duration or idle-clip fallback. */
    public static float duration(String state, GunDefinition definition) {
        return AnimationDurationResolver.authoredDuration(state, definition);
    }

    static float duration(String state, GunDefinition definition,
                          GunAnimationCache.AnimationSet animations) {
        return AnimationDurationResolver.authoredDuration(state, definition, animations);
    }
}
