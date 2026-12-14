package com.sgr792.gwo.api.event;

import com.sgr792.gwo.api.GwoApi.InstalledModule;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Successful inventory-backed refit, after compatibility and inventory checks and state commit. */
public final class AttachmentsChangedEvent extends WeaponEvent {
    private final List<InstalledModule> before, after;
    public AttachmentsChangedEvent(ServerPlayer p, ItemStack w, List<InstalledModule> before, List<InstalledModule> after) {
        super(p, w); this.before = List.copyOf(before); this.after = List.copyOf(after);
    }
    public List<InstalledModule> getBefore() { return before; }
    public List<InstalledModule> getAfter() { return after; }
}
