package com.sgr792.gwo.modular;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.ContentWeaponItem;
import com.sgr792.gwo.item.GunData;
import net.minecraft.world.item.ItemStack;

/** Shared client/server eligibility rules for the persistent tactical-stance selector. */
public final class TacticalStanceEligibility {
    private TacticalStanceEligibility() {
    }

    public static Result evaluate(ItemStack stack, GunDefinition definition) {
        return evaluate(stack, definition, HybridSightState::active);
    }

    public static Result evaluate(ItemStack stack, GunDefinition definition,
                                  java.util.function.BiFunction<ItemStack, GunDefinition,
                                          HybridSightState.ActiveSight> resolveHybrid) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof ContentWeaponItem)
                || definition == null || definition.isMeleeWeapon()
                || definition.cantedAim() == null || !definition.cantedAim().enabled()) {
            return new Result(false, false, Reason.UNSUPPORTED);
        }
        if (resolveHybrid.apply(stack, definition) != null) {
            return new Result(true, false, Reason.HYBRID_OPTIC);
        }
        float scopeRate = GunData.scopeRate(stack);
        if (Float.isFinite(scopeRate) && scopeRate > 1.0001F) {
            return new Result(true, false, Reason.MAGNIFIED_OPTIC);
        }
        return new Result(true, true, Reason.AVAILABLE);
    }

    public enum Reason {
        AVAILABLE,
        UNSUPPORTED,
        MAGNIFIED_OPTIC,
        HYBRID_OPTIC
    }

    public record Result(boolean supported, boolean allowed, Reason reason) {
    }
}
