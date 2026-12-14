package com.sgr792.gwo.modular;

import com.sgr792.gwo.item.ContentWeaponItem;
import net.minecraft.world.item.ItemStack;

public final class GunViews {
    private GunViews() {
    }

    public static IGunView view(ItemStack stack) {
        return stack.getItem() instanceof ContentWeaponItem gunItem ? gunItem.getModule() : null;
    }
}
