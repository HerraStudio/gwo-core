package com.sgr792.gwo.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntityPassengerInvoker {
    @Invoker("canAddPassenger")
    boolean gwo$canAddPassenger(Entity passenger);
}
