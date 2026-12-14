package com.sgr792.gwo.modular.fire;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.FireMode;
import com.sgr792.gwo.modular.ContentGunModule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class ChargeFireMode extends AbstractGwoFireMode {
    ChargeFireMode() {
        super(FireMode.CHARGE);
    }

    @Override
    public boolean triggerServerShoot(ContentGunModule gun, ServerPlayer player, ItemStack stack,
                                      GunDefinition definition, ServerGunFireContext context) {
        if (context.chargeTicks() < definition.chargeMinTicks()) {
            return false;
        }
        float charge = Math.min(context.chargeTicks() / (float) definition.chargeMaxTicks(), 1.0F);
        return fireSingle(gun, player, stack, definition, charge, false, context);
    }
}
