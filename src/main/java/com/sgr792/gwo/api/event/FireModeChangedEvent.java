package com.sgr792.gwo.api.event;

import com.sgr792.gwo.api.GwoApi.FiringMode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Post-commit mode change. No event when only one mode exists or a weapon transforms. */
public final class FireModeChangedEvent extends WeaponEvent {
    private final FiringMode previous, current;
    public FireModeChangedEvent(ServerPlayer p, ItemStack w, FiringMode previous, FiringMode current) {
        super(p, w); this.previous = previous; this.current = current;
    }
    public FiringMode getPrevious() { return previous; }
    public FiringMode getCurrent() { return current; }
}
