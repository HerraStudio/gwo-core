package com.sgr792.gwo.modular.fire;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.FireMode;
import com.sgr792.gwo.modular.ContentGunModule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

abstract class AbstractGwoFireMode implements IGwoFireMode {
    private final FireMode mode;

    protected AbstractGwoFireMode(FireMode mode) {
        this.mode = mode;
    }

    @Override
    public FireMode mode() {
        return mode;
    }

    protected boolean fireSingle(ContentGunModule gun, ServerPlayer player, ItemStack stack,
                                 GunDefinition definition, float charge, boolean burstContinuation,
                                 ServerGunFireContext context) {
        return gun.fireSingle(player, stack, definition, charge, burstContinuation,
                context.aiming(), context.aimingProgress(),
                context.gunKickPitch(), context.gunKickYaw(),
                context.aimDirection(), context.fireEventId());
    }
}
