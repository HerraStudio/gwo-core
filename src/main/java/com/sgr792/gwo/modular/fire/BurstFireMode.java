package com.sgr792.gwo.modular.fire;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.FireMode;
import com.sgr792.gwo.modular.ContentGunModule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class BurstFireMode extends AbstractGwoFireMode {
    BurstFireMode() {
        super(FireMode.BURST);
    }

    @Override
    public boolean shouldStopAfterClientShot(GunDefinition definition, int fireCount) {
        return fireCount >= definition.burstCount();
    }

    @Override
    public boolean triggerServerShoot(ContentGunModule gun, ServerPlayer player, ItemStack stack,
                                      GunDefinition definition, ServerGunFireContext context) {
        return fireSingle(gun, player, stack, definition, 0.0F, false, context);
    }
}
