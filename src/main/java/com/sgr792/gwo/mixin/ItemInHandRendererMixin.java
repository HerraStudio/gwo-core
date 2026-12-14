package com.sgr792.gwo.mixin;

import com.sgr792.gwo.client.accessor.DualHandItemAccessor;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin implements DualHandItemAccessor {
    private ItemStack mainHandItem;

    @Override
    public ItemStack gwo$getMainHandItem() {
        return mainHandItem;
    }

    @Override
    public void gwo$setMainHandItem(ItemStack stack) {
        this.mainHandItem = stack;
    }
}
