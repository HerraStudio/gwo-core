package com.sgr792.gwo.modular;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import net.minecraft.world.item.ItemStack;

/** Shared chamber decisions; loading one round and cycling after a shot are independent. */
public final class GunCyclePolicy {
    private GunCyclePolicy() {
    }

    public static boolean mechanicalCycleEnabled(GunDefinition definition) {
        return definition != null && definition.cycleAction() != null
                && definition.cycleAction().enabled();
    }

    public static boolean automaticPerRoundChamber(GunDefinition definition) {
        return definition != null && definition.perRoundReload() != null
                && definition.perRoundReload().enabled() && !mechanicalCycleEnabled(definition);
    }

    public static boolean canFire(GunDefinition definition, int ammo,
                                  boolean chamberLoaded, boolean cycleRequired) {
        return definition != null && ammo > 0
                && (!mechanicalCycleEnabled(definition) || chamberLoaded && !cycleRequired);
    }

    /** Old saved pump flags must not lock a definition that now explicitly disables cycling. */
    public static void normalizeAutomaticChamber(ItemStack gun, GunDefinition definition) {
        if (gun == null || gun.isEmpty() || !automaticPerRoundChamber(definition)) return;
        boolean loaded = GunData.ammo(gun) > 0;
        if (GunData.chamberLoaded(gun) != loaded || GunData.cycleRequired(gun)
                || GunData.cycleReadyAtMs(gun) != 0L) {
            GunData.setChamberState(gun, loaded, false);
        }
    }

    public static boolean reloadCompletesChamber(GunDefinition definition, boolean requested) {
        return requested || automaticPerRoundChamber(definition);
    }
}
