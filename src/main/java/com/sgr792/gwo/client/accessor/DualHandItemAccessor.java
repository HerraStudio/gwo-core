package com.sgr792.gwo.client.accessor;

import net.minecraft.world.item.ItemStack;

public interface DualHandItemAccessor {
    ItemStack gwo$getMainHandItem();

    void gwo$setMainHandItem(ItemStack stack);
}
